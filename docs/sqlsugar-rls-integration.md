# SqlSugar ORM 与 PostgreSQL RLS 集成指南

## 概述

本文档说明如何在 .NET Core 应用中使用 SqlSugar ORM 框架与 PostgreSQL 行级安全策略（RLS）集成，实现自动的会话变量管理和事务级别的安全控制。

## 核心组件

### 1. RLS 会话管理服务

```csharp
// Services/IRlsSessionService.cs
using SqlSugar;
using System.Text.Json;

namespace YourApp.Services
{
    public interface IRlsSessionService
    {
        Task SetRlsSessionAsync(OptimizedUser user, ISqlSugarClient db);
        Task ClearRlsSessionAsync(ISqlSugarClient db);
        Task<bool> ValidateRlsSessionAsync(ISqlSugarClient db);
    }

    public class RlsSessionService : IRlsSessionService
    {
        private readonly ILogger<RlsSessionService> _logger;

        public RlsSessionService(ILogger<RlsSessionService> logger)
        {
            _logger = logger;
        }

        public async Task SetRlsSessionAsync(OptimizedUser user, ISqlSugarClient db)
        {
            if (user == null)
            {
                _logger.LogWarning("User is null, skipping RLS session setup");
                return;
            }

            try
            {
                var userJson = JsonSerializer.Serialize(new
                {
                    userId = user.UserId,
                    accessMode = user.AccessMode,
                    countries = user.Countries ?? new List<string>(),
                    userCountry = user.UserCountry
                });

                // 调用数据库函数设置RLS会话变量
                await db.Ado.ExecuteCommandAsync("SELECT setup_rls_for_user(@userJson)", 
                    new { userJson });

                _logger.LogDebug("RLS session variables set for user: {UserId}", user.UserId);
            }
            catch (Exception ex)
            {
                _logger.LogError(ex, "Failed to set RLS session variables for user: {UserId}", user.UserId);
                throw;
            }
        }

        public async Task ClearRlsSessionAsync(ISqlSugarClient db)
        {
            try
            {
                await db.Ado.ExecuteCommandAsync("SELECT clear_rls_session_variables()");
                _logger.LogDebug("RLS session variables cleared");
            }
            catch (Exception ex)
            {
                _logger.LogError(ex, "Failed to clear RLS session variables");
                // 不抛出异常，避免影响事务回滚
            }
        }

        public async Task<bool> ValidateRlsSessionAsync(ISqlSugarClient db)
        {
            try
            {
                var result = await db.Ado.GetDataTableAsync("SELECT * FROM rls_session_status");
                if (result.Rows.Count > 0)
                {
                    var row = result.Rows[0];
                    var rlsActive = Convert.ToBoolean(row["rls_active"]);
                    return rlsActive;
                }
                return false;
            }
            catch (Exception ex)
            {
                _logger.LogError(ex, "Failed to validate RLS session");
                return false;
            }
        }
    }
}
```

### 2. SqlSugar RLS 拦截器

```csharp
// Infrastructure/SqlSugar/RlsInterceptor.cs
using SqlSugar;

namespace YourApp.Infrastructure.SqlSugar
{
    public class RlsInterceptor
    {
        private readonly IServiceProvider _serviceProvider;
        private readonly ILogger<RlsInterceptor> _logger;
        private static readonly AsyncLocal<bool> _rlsSetupComplete = new();

        public RlsInterceptor(IServiceProvider serviceProvider, ILogger<RlsInterceptor> logger)
        {
            _serviceProvider = serviceProvider;
            _logger = logger;
        }

        public void OnExecutingChangeBefore(string sql, SugarParameter[] pars)
        {
            // 跳过RLS设置相关的SQL，避免递归
            if (IsRlsRelatedSql(sql) || _rlsSetupComplete.Value)
            {
                return;
            }

            SetupRlsSession();
        }

        public void OnLogExecuting(string sql, SugarParameter[] pars)
        {
            _logger.LogDebug("Executing SQL with RLS: {Sql}", sql);
        }

        private bool IsRlsRelatedSql(string sql)
        {
            var normalizedSql = sql.ToLowerInvariant().Trim();
            return normalizedSql.Contains("setup_rls_for_user") ||
                   normalizedSql.Contains("clear_rls_session_variables") ||
                   normalizedSql.Contains("set_rls_session_variables") ||
                   normalizedSql.Contains("rls_session_status");
        }

        private void SetupRlsSession()
        {
            if (_rlsSetupComplete.Value)
            {
                return;
            }

            try
            {
                using var scope = _serviceProvider.CreateScope();
                var httpContextAccessor = scope.ServiceProvider.GetService<IHttpContextAccessor>();
                var rlsSessionService = scope.ServiceProvider.GetService<IRlsSessionService>();

                if (httpContextAccessor?.HttpContext != null && rlsSessionService != null)
                {
                    var user = httpContextAccessor.HttpContext.GetCurrentUser();
                    if (user != null)
                    {
                        var db = scope.ServiceProvider.GetService<ISqlSugarClient>();
                        if (db != null)
                        {
                            _rlsSetupComplete.Value = true;
                            try
                            {
                                // 同步执行，因为拦截器不支持异步
                                Task.Run(async () => await rlsSessionService.SetRlsSessionAsync(user, db)).Wait();
                                _logger.LogDebug("RLS session setup completed for user: {UserId}", user.UserId);
                            }
                            finally
                            {
                                // 重置标志，为下一个请求做准备
                                // 注意：这里不重置，因为同一个请求中可能有多个SQL执行
                            }
                        }
                    }
                }
            }
            catch (Exception ex)
            {
                _logger.LogError(ex, "Failed to setup RLS session in interceptor");
                _rlsSetupComplete.Value = false;
            }
        }
    }
}
```

### 3. 事务管理器

```csharp
// Services/IRlsTransactionManager.cs
using SqlSugar;

namespace YourApp.Services
{
    public interface IRlsTransactionManager
    {
        Task<T> ExecuteInTransactionAsync<T>(Func<ISqlSugarClient, Task<T>> operation);
        Task ExecuteInTransactionAsync(Func<ISqlSugarClient, Task> operation);
        Task<T> ExecuteWithRlsAsync<T>(Func<ISqlSugarClient, Task<T>> operation);
    }

    public class RlsTransactionManager : IRlsTransactionManager
    {
        private readonly ISqlSugarClient _db;
        private readonly IRlsSessionService _rlsSessionService;
        private readonly IHttpContextAccessor _httpContextAccessor;
        private readonly ILogger<RlsTransactionManager> _logger;

        public RlsTransactionManager(
            ISqlSugarClient db,
            IRlsSessionService rlsSessionService,
            IHttpContextAccessor httpContextAccessor,
            ILogger<RlsTransactionManager> logger)
        {
            _db = db;
            _rlsSessionService = rlsSessionService;
            _httpContextAccessor = httpContextAccessor;
            _logger = logger;
        }

        public async Task<T> ExecuteInTransactionAsync<T>(Func<ISqlSugarClient, Task<T>> operation)
        {
            var user = _httpContextAccessor.HttpContext?.GetCurrentUser();
            var transactionId = Guid.NewGuid().ToString("N")[..8];

            try
            {
                _logger.LogDebug("Starting transaction {TransactionId} for user: {UserId}", transactionId, user?.UserId);
                
                await _db.Ado.BeginTranAsync();

                // 设置RLS会话变量
                if (user != null)
                {
                    await _rlsSessionService.SetRlsSessionAsync(user, _db);
                    
                    // 验证RLS设置是否成功
                    var rlsValid = await _rlsSessionService.ValidateRlsSessionAsync(_db);
                    if (!rlsValid)
                    {
                        _logger.LogWarning("RLS session validation failed for user: {UserId}", user.UserId);
                    }
                }

                // 执行业务操作
                var result = await operation(_db);

                await _db.Ado.CommitTranAsync();
                _logger.LogDebug("Transaction {TransactionId} committed successfully", transactionId);
                
                return result;
            }
            catch (Exception ex)
            {
                _logger.LogError(ex, "Transaction {TransactionId} failed for user: {UserId}", transactionId, user?.UserId);
                
                try
                {
                    await _db.Ado.RollbackTranAsync();
                    _logger.LogDebug("Transaction {TransactionId} rolled back", transactionId);
                }
                catch (Exception rollbackEx)
                {
                    _logger.LogError(rollbackEx, "Failed to rollback transaction {TransactionId}", transactionId);
                }
                
                throw;
            }
            finally
            {
                // 清理RLS会话变量
                try
                {
                    await _rlsSessionService.ClearRlsSessionAsync(_db);
                    _logger.LogDebug("RLS session cleared for transaction {TransactionId}", transactionId);
                }
                catch (Exception ex)
                {
                    _logger.LogError(ex, "Failed to clear RLS session variables for transaction {TransactionId}", transactionId);
                }
            }
        }

        public async Task ExecuteInTransactionAsync(Func<ISqlSugarClient, Task> operation)
        {
            await ExecuteInTransactionAsync(async db =>
            {
                await operation(db);
                return true;
            });
        }

        public async Task<T> ExecuteWithRlsAsync<T>(Func<ISqlSugarClient, Task<T>> operation)
        {
            var user = _httpContextAccessor.HttpContext?.GetCurrentUser();

            if (user != null)
            {
                await _rlsSessionService.SetRlsSessionAsync(user, _db);
            }

            try
            {
                return await operation(_db);
            }
            finally
            {
                if (user != null)
                {
                    await _rlsSessionService.ClearRlsSessionAsync(_db);
                }
            }
        }
    }
}
```

### 4. SqlSugar 配置

```csharp
// Infrastructure/SqlSugar/SqlSugarConfig.cs
using SqlSugar;

namespace YourApp.Infrastructure.SqlSugar
{
    public static class SqlSugarConfig
    {
        public static void AddSqlSugar(this IServiceCollection services, IConfiguration configuration)
        {
            // 注册服务
            services.AddScoped<IRlsSessionService, RlsSessionService>();
            services.AddScoped<IRlsTransactionManager, RlsTransactionManager>();
            services.AddScoped<RlsInterceptor>();

            // 配置SqlSugar
            services.AddSqlSugar(config =>
            {
                config.ConnectionString = configuration.GetConnectionString("DefaultConnection");
                config.DbType = DbType.PostgreSQL;
                config.IsAutoCloseConnection = true;
                config.InitKeyType = InitKeyType.Attribute;
                
                // 配置更多选项
                config.MoreSettings = new ConnMoreSettings()
                {
                    IsAutoRemoveDataCache = true,
                    SqlServerCodeFirstNvarchar = true
                };
            }, serviceLifetime: ServiceLifetime.Scoped);

            // 配置拦截器
            services.AddScoped<ISqlSugarClient>(provider =>
            {
                var db = provider.GetService<SqlSugarScope>();
                var interceptor = provider.GetService<RlsInterceptor>();
                
                // 添加拦截器
                db.Aop.OnExecutingChangeBefore = interceptor.OnExecutingChangeBefore;
                db.Aop.OnLogExecuting = interceptor.OnLogExecuting;

                return db;
            });
        }
    }
}
```

### 5. 实体模型

```csharp
// Models/BusinessData.cs
using SqlSugar;

namespace YourApp.Models
{
    [SugarTable("business_data")]
    public class BusinessData
    {
        [SugarColumn(IsPrimaryKey = true, IsIdentity = true)]
        public int Id { get; set; }

        [SugarColumn(ColumnName = "country_code")]
        public string CountryCode { get; set; }

        [SugarColumn(ColumnName = "sensitive_column")]
        public string SensitiveColumn { get; set; }

        [SugarColumn(ColumnName = "other_column")]
        public string OtherColumn { get; set; }

        [SugarColumn(ColumnName = "created_at")]
        public DateTime CreatedAt { get; set; }
    }

    [SugarTable("rls_audit_log")]
    public class RlsAuditLog
    {
        [SugarColumn(IsPrimaryKey = true, IsIdentity = true)]
        public int Id { get; set; }

        [SugarColumn(ColumnName = "user_id")]
        public string UserId { get; set; }

        [SugarColumn(ColumnName = "access_mode")]
        public string AccessMode { get; set; }

        [SugarColumn(ColumnName = "countries")]
        public string Countries { get; set; }

        [SugarColumn(ColumnName = "user_country")]
        public string UserCountry { get; set; }

        [SugarColumn(ColumnName = "table_name")]
        public string TableName { get; set; }

        [SugarColumn(ColumnName = "operation")]
        public string Operation { get; set; }

        [SugarColumn(ColumnName = "timestamp")]
        public DateTime Timestamp { get; set; }
    }
}
```

### 6. 业务服务示例

```csharp
// Services/BusinessDataService.cs
using SqlSugar;

namespace YourApp.Services
{
    public interface IBusinessDataService
    {
        Task<List<BusinessData>> GetBusinessDataAsync();
        Task<BusinessData> GetBusinessDataByIdAsync(int id);
        Task<BusinessData> CreateBusinessDataAsync(BusinessData data);
        Task<int> UpdateBusinessDataAsync(BusinessData data);
        Task<bool> DeleteBusinessDataAsync(int id);
        Task<List<BusinessData>> GetBusinessDataByCountryAsync(string countryCode);
    }

    public class BusinessDataService : IBusinessDataService
    {
        private readonly IRlsTransactionManager _transactionManager;
        private readonly ISqlSugarClient _db;
        private readonly ILogger<BusinessDataService> _logger;

        public BusinessDataService(
            IRlsTransactionManager transactionManager,
            ISqlSugarClient db,
            ILogger<BusinessDataService> logger)
        {
            _transactionManager = transactionManager;
            _db = db;
            _logger = logger;
        }

        public async Task<List<BusinessData>> GetBusinessDataAsync()
        {
            return await _transactionManager.ExecuteInTransactionAsync(async db =>
            {
                // RLS会话变量已自动设置，查询会自动过滤
                var result = await db.Queryable<BusinessData>()
                    .OrderBy(x => x.CreatedAt)
                    .ToListAsync();

                _logger.LogInformation("Retrieved {Count} business data records with RLS filtering", result.Count);
                return result;
            });
        }

        public async Task<BusinessData> GetBusinessDataByIdAsync(int id)
        {
            return await _transactionManager.ExecuteInTransactionAsync(async db =>
            {
                var result = await db.Queryable<BusinessData>()
                    .Where(x => x.Id == id)
                    .FirstAsync();

                if (result != null)
                {
                    _logger.LogInformation("Retrieved business data: {Id} for country: {Country}", id, result.CountryCode);
                }

                return result;
            });
        }

        public async Task<BusinessData> CreateBusinessDataAsync(BusinessData data)
        {
            return await _transactionManager.ExecuteInTransactionAsync(async db =>
            {
                // RLS会自动验证用户是否有权限创建此国家的数据
                var result = await db.Insertable(data).ExecuteReturnEntityAsync();
                
                _logger.LogInformation("Created business data: {Id} for country: {Country}", 
                    result.Id, result.CountryCode);
                
                return result;
            });
        }

        public async Task<int> UpdateBusinessDataAsync(BusinessData data)
        {
            return await _transactionManager.ExecuteInTransactionAsync(async db =>
            {
                // RLS会确保只能更新用户有权限的数据
                var result = await db.Updateable(data)
                    .Where(x => x.Id == data.Id)
                    .ExecuteCommandAsync();

                _logger.LogInformation("Updated business data: {Id}, affected rows: {Count}", data.Id, result);
                return result;
            });
        }

        public async Task<bool> DeleteBusinessDataAsync(int id)
        {
            return await _transactionManager.ExecuteInTransactionAsync(async db =>
            {
                // RLS会确保只能删除用户有权限的数据
                var result = await db.Deleteable<BusinessData>()
                    .Where(x => x.Id == id)
                    .ExecuteCommandAsync();

                var success = result > 0;
                _logger.LogInformation("Delete business data: {Id}, success: {Success}", id, success);
                
                return success;
            });
        }

        public async Task<List<BusinessData>> GetBusinessDataByCountryAsync(string countryCode)
        {
            return await _transactionManager.ExecuteInTransactionAsync(async db =>
            {
                // 结合RLS和业务逻辑过滤
                var result = await db.Queryable<BusinessData>()
                    .Where(x => x.CountryCode == countryCode)
                    .OrderBy(x => x.CreatedAt)
                    .ToListAsync();

                _logger.LogInformation("Retrieved {Count} business data records for country: {Country}", 
                    result.Count, countryCode);
                
                return result;
            });
        }
    }
}
```

### 7. 程序配置

```csharp
// Program.cs
using YourApp.Infrastructure.SqlSugar;
using YourApp.Services;

var builder = WebApplication.CreateBuilder(args);

// 添加SqlSugar配置
builder.Services.AddSqlSugar(builder.Configuration);

// 注册业务服务
builder.Services.AddScoped<IBusinessDataService, BusinessDataService>();
builder.Services.AddHttpContextAccessor();

var app = builder.Build();

// 应用RLS策略（启动时执行一次）
using (var scope = app.Services.CreateScope())
{
    var db = scope.ServiceProvider.GetRequiredService<ISqlSugarClient>();
    
    // 应用RLS策略到business_data表
    await db.Ado.ExecuteCommandAsync("SELECT create_enhanced_country_rls_policy('business_data', 'country_code', 'public')");
    
    app.Logger.LogInformation("RLS policies applied successfully");
}

app.Run();
```

## 使用示例

### 控制器中的使用

```csharp
[ApiController]
[Route("api/[controller]")]
public class BusinessDataController : ControllerBase
{
    private readonly IBusinessDataService _businessDataService;

    public BusinessDataController(IBusinessDataService businessDataService)
    {
        _businessDataService = businessDataService;
    }

    [HttpGet]
    public async Task<ActionResult<List<BusinessData>>> GetBusinessData()
    {
        var data = await _businessDataService.GetBusinessDataAsync();
        return Ok(data);
    }

    [HttpPost]
    public async Task<ActionResult<BusinessData>> CreateBusinessData([FromBody] BusinessData data)
    {
        var result = await _businessDataService.CreateBusinessDataAsync(data);
        return CreatedAtAction(nameof(GetBusinessData), new { id = result.Id }, result);
    }
}
```

## 性能优化建议

1. **连接池配置**：合理配置数据库连接池大小
2. **批量操作**：对于大量数据操作，使用批量插入/更新
3. **查询优化**：利用PostgreSQL分区裁剪优化查询
4. **缓存策略**：合理使用SqlSugar的查询缓存
5. **监控告警**：监控RLS策略的性能影响

## 注意事项

1. **事务范围**：RLS会话变量在事务范围内有效
2. **异常处理**：确保异常情况下正确清理会话变量
3. **并发安全**：每个HTTP请求使用独立的数据库连接
4. **日志记录**：详细记录RLS相关操作以便审计
5. **测试覆盖**：编写完整的单元测试和集成测试

