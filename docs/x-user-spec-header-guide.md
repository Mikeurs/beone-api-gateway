# X-User-Spec Header 使用指南

## 概述

`X-User-Spec` 是 BeOne API Gateway 传递给下游服务的优化用户信息头。它使用 Base64 编码的 JSON 格式，包含用户身份、权限和国家访问控制信息，专为下游服务的高效解析和使用而设计。

## Header 格式

```
X-User-Spec: <Base64-encoded-JSON>
```

解码后的 JSON 结构：

```json
{
  "userId": "string",
  "displayName": "string", 
  "mail": "string",
  "groupIds": ["groupId1", "groupId2"],
  "userCountry": "string",
  "accessMode": "string",
  "countries": ["country1", "country2"]
}
```

## 字段说明

| 字段 | 类型 | 说明 | 示例 |
|------|------|------|------|
| `userId` | string | 用户唯一标识符 (AAD oid) | "12345678-1234-1234-1234-123456789abc" |
| `displayName` | string | 用户显示名称 | "张三" |
| `mail` | string | 用户邮箱地址 | "zhangsan@company.com" |
| `groupIds` | array | 用户所属组ID列表 | ["group1", "group2"] |
| `userCountry` | string | 用户所在国家代码 | "US", "CN", "DE" |
| `accessMode` | string | 国家访问控制模式 | "restricted", "allowed", "user_only", "empty" |
| `countries` | array | 访问控制国家列表 | ["CN", "RU"] |

## 访问控制模式说明

| 模式 | 说明 | countries 含义 |
|------|------|----------------|
| `restricted` | 限制模式 | 禁止访问的国家列表 |
| `allowed` | 允许模式 | 只允许访问的国家列表 |
| `user_only` | 仅用户国家 | 只允许访问用户自己的国家 |
| `empty` | 空模式 | 拒绝所有访问 |

## .NET Core 集成示例

### 1. 创建模型类

```csharp
// Models/OptimizedUser.cs
using System.Text.Json.Serialization;

namespace YourApp.Models
{
    public class OptimizedUser
    {
        [JsonPropertyName("userId")]
        public string UserId { get; set; }

        [JsonPropertyName("displayName")]
        public string DisplayName { get; set; }

        [JsonPropertyName("mail")]
        public string Mail { get; set; }

        [JsonPropertyName("groupIds")]
        public List<string> GroupIds { get; set; } = new List<string>();

        [JsonPropertyName("userCountry")]
        public string UserCountry { get; set; }

        [JsonPropertyName("accessMode")]
        public string AccessMode { get; set; }

        [JsonPropertyName("countries")]
        public List<string> Countries { get; set; } = new List<string>();
    }

    public enum CountryAccessMode
    {
        Restricted,
        Allowed,
        UserOnly,
        Empty
    }
}
```

### 2. 创建解析服务

```csharp
// Services/UserSpecService.cs
using System.Text;
using System.Text.Json;
using YourApp.Models;

namespace YourApp.Services
{
    public interface IUserSpecService
    {
        OptimizedUser ParseUserSpec(string encodedUserSpec);
        bool CheckCountryAccess(OptimizedUser user, string targetCountry);
    }
ß
    public class UserSpecService : IUserSpecService
    {
        private readonly ILogger<UserSpecService> _logger;

        public UserSpecService(ILogger<UserSpecService> logger)
        {
            _logger = logger;
        }

        public OptimizedUser ParseUserSpec(string encodedUserSpec)
        {
            try
            {
                if (string.IsNullOrEmpty(encodedUserSpec))
                {
                    _logger.LogWarning("X-User-Spec header is empty");
                    return null;
                }

                // Base64 解码
                var jsonBytes = Convert.FromBase64String(encodedUserSpec);
                var jsonString = Encoding.UTF8.GetString(jsonBytes);

                // JSON 反序列化
                var options = new JsonSerializerOptions
                {
                    PropertyNameCaseInsensitive = true
                };
                
                var user = JsonSerializer.Deserialize<OptimizedUser>(jsonString, options);
                
                _logger.LogDebug("Successfully parsed user spec for user: {UserId}", user?.UserId);
                return user;
            }
            catch (Exception ex)
            {
                _logger.LogError(ex, "Failed to parse X-User-Spec header: {EncodedUserSpec}", encodedUserSpec);
                return null;
            }
        }

        public bool CheckCountryAccess(OptimizedUser user, string targetCountry)
        {
            if (user == null || string.IsNullOrEmpty(targetCountry))
            {
                return false;
            }

            var accessMode = Enum.TryParse<CountryAccessMode>(user.AccessMode, true, out var mode) 
                ? mode 
                : CountryAccessMode.Empty;

            return accessMode switch
            {
                CountryAccessMode.Restricted => !user.Countries.Contains(targetCountry),
                CountryAccessMode.Allowed => user.Countries.Contains(targetCountry),
                CountryAccessMode.UserOnly => targetCountry.Equals(user.UserCountry, StringComparison.OrdinalIgnoreCase),
                CountryAccessMode.Empty => false,
                _ => false
            };
        }
    }
}
```

### 3. 创建中间件

```csharp
// Middleware/UserSpecMiddleware.cs
using YourApp.Models;
using YourApp.Services;

namespace YourApp.Middleware
{
    public class UserSpecMiddleware
    {
        private readonly RequestDelegate _next;
        private readonly ILogger<UserSpecMiddleware> _logger;

        public UserSpecMiddleware(RequestDelegate next, ILogger<UserSpecMiddleware> logger)
        {
            _next = next;
            _logger = logger;
        }

        public async Task InvokeAsync(HttpContext context, IUserSpecService userSpecService)
        {
            // 解析 X-User-Spec header
            if (context.Request.Headers.TryGetValue("X-User-Spec", out var userSpecHeader))
            {
                var user = userSpecService.ParseUserSpec(userSpecHeader.FirstOrDefault());
                if (user != null)
                {
                    // 将用户信息添加到 HttpContext.Items 中
                    context.Items["CurrentUser"] = user;
                    
                    _logger.LogInformation("User authenticated: {UserId} from {UserCountry}", 
                        user.UserId, user.UserCountry);
                }
            }

            await _next(context);
        }
    }
}
```

### 4. 依赖注入配置

```csharp
// Program.cs 或 Startup.cs
using YourApp.Services;
using YourApp.Middleware;

var builder = WebApplication.CreateBuilder(args);

// 注册服务
builder.Services.AddScoped<IUserSpecService, UserSpecService>();

var app = builder.Build();

// 使用中间件
app.UseMiddleware<UserSpecMiddleware>();

app.Run();
```

### 5. 控制器中使用

```csharp
// Controllers/BusinessController.cs
using Microsoft.AspNetCore.Mvc;
using YourApp.Models;
using YourApp.Services;

namespace YourApp.Controllers
{
    [ApiController]
    [Route("api/[controller]")]
    public class BusinessController : ControllerBase
    {
        private readonly IUserSpecService _userSpecService;
        private readonly ILogger<BusinessController> _logger;

        public BusinessController(IUserSpecService userSpecService, ILogger<BusinessController> logger)
        {
            _userSpecService = userSpecService;
            _logger = logger;
        }

        [HttpGet("data/{country}")]
        public IActionResult GetBusinessData(string country)
        {
            // 从 HttpContext.Items 获取当前用户
            var currentUser = HttpContext.Items["CurrentUser"] as OptimizedUser;
            
            if (currentUser == null)
            {
                return Unauthorized("User information not found");
            }

            // 检查国家访问权限
            if (!_userSpecService.CheckCountryAccess(currentUser, country))
            {
                _logger.LogWarning("User {UserId} denied access to country {Country}", 
                    currentUser.UserId, country);
                return Forbid($"Access denied for country: {country}");
            }

            // 返回业务数据
            var data = GetBusinessDataForCountry(country);
            return Ok(data);
        }

        [HttpGet("user-info")]
        public IActionResult GetCurrentUserInfo()
        {
            var currentUser = HttpContext.Items["CurrentUser"] as OptimizedUser;
            
            if (currentUser == null)
            {
                return Unauthorized();
            }

            return Ok(new
            {
                UserId = currentUser.UserId,
                DisplayName = currentUser.DisplayName,
                Mail = currentUser.Mail,
                UserCountry = currentUser.UserCountry,
                AccessMode = currentUser.AccessMode,
                AccessibleCountries = GetAccessibleCountries(currentUser)
            });
        }

        private List<string> GetAccessibleCountries(OptimizedUser user)
        {
            // 根据访问模式计算可访问的国家列表
            var allCountries = new List<string> { "US", "CN", "DE", "JP", "UK", "FR" }; // 示例国家列表

            return user.AccessMode.ToLower() switch
            {
                "restricted" => allCountries.Except(user.Countries).ToList(),
                "allowed" => user.Countries.ToList(),
                "user_only" => new List<string> { user.UserCountry },
                "empty" => new List<string>(),
                _ => new List<string>()
            };
        }

        private object GetBusinessDataForCountry(string country)
        {
            // 模拟业务数据
            return new
            {
                Country = country,
                Data = $"Business data for {country}",
                Timestamp = DateTime.UtcNow
            };
        }
    }
}
```

### 6. 扩展方法（可选）

```csharp
// Extensions/HttpContextExtensions.cs
using YourApp.Models;

namespace YourApp.Extensions
{
    public static class HttpContextExtensions
    {
        public static OptimizedUser GetCurrentUser(this HttpContext context)
        {
            return context.Items["CurrentUser"] as OptimizedUser;
        }

        public static bool HasCurrentUser(this HttpContext context)
        {
            return context.GetCurrentUser() != null;
        }

        public static bool CanAccessCountry(this HttpContext context, string country)
        {
            var user = context.GetCurrentUser();
            if (user == null) return false;

            // 这里可以注入 IUserSpecService 进行更复杂的检查
            // 简化版本的检查
            return user.AccessMode.ToLower() switch
            {
                "restricted" => !user.Countries.Contains(country),
                "allowed" => user.Countries.Contains(country),
                "user_only" => country.Equals(user.UserCountry, StringComparison.OrdinalIgnoreCase),
                "empty" => false,
                _ => false
            };
        }
    }
}
```

## 使用示例

### 基本用法

```csharp
// 在控制器中
var user = HttpContext.GetCurrentUser();
if (user != null)
{
    Console.WriteLine($"Current user: {user.DisplayName} ({user.UserId})");
    Console.WriteLine($"User country: {user.UserCountry}");
    Console.WriteLine($"Access mode: {user.AccessMode}");
}

// 检查国家访问权限
if (HttpContext.CanAccessCountry("CN"))
{
    // 处理中国数据
}
```

### 与数据库查询结合

```csharp
// 在服务层中应用国家过滤
public async Task<List<BusinessData>> GetBusinessDataAsync(OptimizedUser user)
{
    var query = _dbContext.BusinessData.AsQueryable();

    // 根据用户的国家访问权限过滤数据
    switch (user.AccessMode.ToLower())
    {
        case "restricted":
            query = query.Where(d => !user.Countries.Contains(d.CountryCode));
            break;
        case "allowed":
            query = query.Where(d => user.Countries.Contains(d.CountryCode));
            break;
        case "user_only":
            query = query.Where(d => d.CountryCode == user.UserCountry);
            break;
        case "empty":
            return new List<BusinessData>(); // 返回空列表
    }

    return await query.ToListAsync();
}
```

## 错误处理

```csharp
public class GlobalExceptionHandler : IExceptionHandler
{
    public async ValueTask<bool> TryHandleAsync(
        HttpContext httpContext, 
        Exception exception, 
        CancellationToken cancellationToken)
    {
        if (exception is UnauthorizedAccessException)
        {
            httpContext.Response.StatusCode = 401;
            await httpContext.Response.WriteAsync("Unauthorized access");
            return true;
        }

        if (exception is CountryAccessDeniedException)
        {
            httpContext.Response.StatusCode = 403;
            await httpContext.Response.WriteAsync("Country access denied");
            return true;
        }

        return false;
    }
}
```

## 最佳实践

1. **缓存用户信息**：在请求生命周期内缓存解析后的用户信息
2. **日志记录**：记录访问控制决策以便审计
3. **性能考虑**：避免重复解析同一个header
4. **安全性**：验证header的完整性和来源
5. **向后兼容**：同时支持旧的HEADER_USER格式

## 注意事项

- X-User-Spec header 由 API Gateway 自动生成和注入
- 下游服务不应该修改或转发此header
- 如果header解析失败，应该有合适的降级处理机制
- 国家代码使用 ISO 3166-1 alpha-2 标准（如：US, CN, DE）

