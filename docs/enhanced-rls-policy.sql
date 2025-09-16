-- PostgreSQL RLS 策略 - 支持限制列表模式
-- 这个脚本创建了支持多种访问控制模式的增强RLS策略

-- Create the partitioned table with LIST partitioning
CREATE TABLE business_data (
    id SERIAL PRIMARY KEY,           -- Primary key
    country_code CHAR(2) NOT NULL,   -- Country Code (e.g., 'US', 'CN', 'DE')
    sensitive_column TEXT,           -- Sensitive business data
    other_column TEXT,               -- Other business data
    created_at TIMESTAMP DEFAULT NOW() -- Timestamp for record creation
) PARTITION BY LIST (country_code);

-- Partition for United States
CREATE TABLE business_data_us PARTITION OF business_data
FOR VALUES IN ('US');
-- Partition for China
CREATE TABLE business_data_cn PARTITION OF business_data
FOR VALUES IN ('CN');
-- Partition for Germany
CREATE TABLE business_data_de PARTITION OF business_data
FOR VALUES IN ('DE');
-- Default partition for unknown or unsupported countries
CREATE TABLE business_data_default PARTITION OF business_data
DEFAULT;


-- 1. 创建增强的国家访问控制函数，支持限制列表模式
CREATE OR REPLACE FUNCTION check_country_access_enhanced(target_country text)
RETURNS boolean AS $$
DECLARE
    access_mode text;
    countries_str text;
    user_country text;
    countries_array text[];
BEGIN
    -- 获取会话变量
    access_mode := current_setting('app.access_mode', true);
    countries_str := current_setting('app.countries', true);
    user_country := current_setting('app.user_country', true);

    -- 如果没有设置访问控制信息，默认拒绝访问
    IF access_mode IS NULL OR access_mode = '' THEN
        RETURN false;
    END IF;

    -- 验证目标国家参数，如果目标国家为空，允许访问
    IF target_country IS NULL OR target_country = '' THEN
        RETURN true;
    END IF;

    -- 解析国家列表
    IF countries_str IS NOT NULL AND countries_str != '' THEN
        countries_array := string_to_array(countries_str, ',');
    ELSE
        countries_array := ARRAY[]::text[];
    END IF;

    -- 根据不同模式进行访问控制判断
    CASE access_mode
        WHEN 'restricted' THEN
            -- 限制模式：如果目标国家在限制列表中，则拒绝访问
            -- 同时确保用户可以访问自己的国家（除非被明确限制）
            IF target_country = ANY(countries_array) THEN
                RETURN false;  -- 在限制列��中，拒绝访问
            ELSE
                RETURN true;   -- 不在限制列表中，允许访问
            END IF;

        WHEN 'allowed' THEN
            -- 允许模式：只有在允许列表中的国家才能访问
            RETURN target_country = ANY(countries_array);

        WHEN 'user_only' THEN
            -- 仅用户国家模式：只允许访问用户自己的国家
            IF user_country IS NULL OR user_country = '' THEN
                RETURN false;
            END IF;
            RETURN target_country = user_country;

        WHEN 'empty' THEN
            -- 空模式：拒绝所有访问
            RETURN false;

        ELSE
            -- 未知模式：默认拒绝访问
            RETURN false;
    END CASE;
END;
$$ LANGUAGE plpgsql STABLE SECURITY DEFINER;

-- 2. 创建通用的增强RLS策略应用函数
CREATE OR REPLACE FUNCTION create_enhanced_country_rls_policy(
    table_name text,
    country_column text DEFAULT 'country_code',
    schema_name text DEFAULT 'public'
)
RETURNS void AS $$
DECLARE
    policy_name text;
    sql_command text;
    partition_record RECORD;
    is_partitioned boolean := false;
BEGIN
    -- 验证输入参数
    IF table_name IS NULL OR table_name = '' THEN
        RAISE EXCEPTION 'Table name cannot be null or empty';
    END IF;

    IF country_column IS NULL OR country_column = '' THEN
        RAISE EXCEPTION 'Country column name cannot be null or empty';
    END IF;

    IF schema_name IS NULL OR schema_name = '' THEN
        RAISE EXCEPTION 'Schema name cannot be null or empty';
    END IF;

    -- 验证表是否存在
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_name = table_name
        AND table_schema = schema_name
    ) THEN
        RAISE EXCEPTION 'Table %.% does not exist', schema_name, table_name;
    END IF;

    -- 检查是否为分区表
    SELECT EXISTS (
        SELECT 1 FROM pg_class c
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE c.relname = table_name
        AND n.nspname = schema_name
        AND c.relkind = 'p'  -- 'p' indicates partitioned table
    ) INTO is_partitioned;

    IF is_partitioned THEN
        RAISE NOTICE 'Table %.% is partitioned. Applying RLS to all partitions...', schema_name, table_name;

        -- 对分区表的每个分区应用RLS策略
        FOR partition_record IN
            SELECT
                schemaname,
                tablename
            FROM pg_tables
            WHERE schemaname = schema_name
            AND EXISTS (
                SELECT 1 FROM pg_inherits i
                JOIN pg_class parent ON parent.oid = i.inhparent
                JOIN pg_class child ON child.oid = i.inhrelid
                JOIN pg_namespace n ON n.oid = parent.relnamespace
                WHERE parent.relname = table_name
                AND child.relname = pg_tables.tablename
                AND n.nspname = schema_name
            )
        LOOP
            -- 为每个分区应用RLS策略
            PERFORM create_enhanced_country_rls_policy_single(partition_record.tablename, country_column, schema_name);
        END LOOP;

        -- 也为主分区表启用RLS（策略继承需要）
        PERFORM create_enhanced_country_rls_policy_single(table_name, country_column, schema_name);
    ELSE
        -- 普通表，直接应用RLS策略
        PERFORM create_enhanced_country_rls_policy_single(table_name, country_column, schema_name);
    END IF;

    RAISE NOTICE 'Enhanced RLS policy applied to table %.% and its partitions (if any)', schema_name, table_name;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 2.1 创建单表RLS策略应用函数（内部使用��
CREATE OR REPLACE FUNCTION create_enhanced_country_rls_policy_single(
    table_name text,
    country_column text DEFAULT 'country_code',
    schema_name text DEFAULT 'public'
)
RETURNS void AS $$
DECLARE
    policy_name text;
    sql_command text;
    full_table_name text;
BEGIN
    -- 构建完整表名
    full_table_name := format('%I.%I', schema_name, table_name);
    policy_name := format('%s_country_policy_enhanced', table_name);

    -- 删除现有策略
    sql_command := format('DROP POLICY IF EXISTS %I ON %s', policy_name, full_table_name);
    EXECUTE sql_command;

    -- 创建增强的RLS策略
    sql_command := format('
        CREATE POLICY %I ON %s
        USING (check_country_access_enhanced(%I))
        WITH CHECK (check_country_access_enhanced(%I))',
        policy_name, full_table_name, country_column, country_column);

    EXECUTE sql_command;

    -- 启用RLS
    sql_command := format('ALTER TABLE %s ENABLE ROW LEVEL SECURITY', full_table_name);
    EXECUTE sql_command;

    RAISE NOTICE 'Enhanced RLS policy % applied to table %', policy_name, full_table_name;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 2.2 创建分区表RLS策略管理函数
CREATE OR REPLACE FUNCTION manage_partitioned_table_rls(
    parent_table_name text,
    action text DEFAULT 'enable', -- 'enable' or 'disable'
    country_column text DEFAULT 'country_code',
    schema_name text DEFAULT 'public'
)
RETURNS void AS $$
DECLARE
    partition_record RECORD;
    sql_command text;
    policy_name text;
    full_table_name text;
BEGIN
    -- 验证action参数
    IF action NOT IN ('enable', 'disable') THEN
        RAISE EXCEPTION 'Action must be either "enable" or "disable"';
    END IF;

    -- 获取所有分区
    FOR partition_record IN
        SELECT
            schemaname,
            tablename
        FROM pg_tables
        WHERE schemaname = schema_name
        AND EXISTS (
            SELECT 1 FROM pg_inherits i
            JOIN pg_class parent ON parent.oid = i.inhparent
            JOIN pg_class child ON child.oid = i.inhrelid
            JOIN pg_namespace n ON n.oid = parent.relnamespace
            WHERE parent.relname = parent_table_name
            AND child.relname = pg_tables.tablename
            AND n.nspname = schema_name
        )
    LOOP
        IF action = 'enable' THEN
            -- 启用RLS并应用策略
            PERFORM create_enhanced_country_rls_policy_single(partition_record.tablename, country_column, schema_name);
        ELSE
            -- 禁用RLS并删除策略
            policy_name := format('%s_country_policy_enhanced', partition_record.tablename);
            full_table_name := format('%I.%I', schema_name, partition_record.tablename);
            sql_command := format('DROP POLICY IF EXISTS %I ON %s', policy_name, full_table_name);
            EXECUTE sql_command;

            sql_command := format('ALTER TABLE %s DISABLE ROW LEVEL SECURITY', full_table_name);
            EXECUTE sql_command;
            RAISE NOTICE 'RLS disabled for partition %', full_table_name;
        END IF;
    END LOOP;

    -- 处理主表
    IF action = 'enable' THEN
        PERFORM create_enhanced_country_rls_policy_single(parent_table_name, country_column, schema_name);
    ELSE
        policy_name := format('%s_country_policy_enhanced', parent_table_name);
        full_table_name := format('%I.%I', schema_name, parent_table_name);
        sql_command := format('DROP POLICY IF EXISTS %I ON %s', policy_name, full_table_name);
        EXECUTE sql_command;

        sql_command := format('ALTER TABLE %s DISABLE ROW LEVEL SECURITY', full_table_name);
        EXECUTE sql_command;
        RAISE NOTICE 'RLS disabled for parent table %', full_table_name;
    END IF;

    RAISE NOTICE 'RLS % completed for partitioned table %.% and all its partitions', action, schema_name, parent_table_name;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 2.3 查看分区表RLS状态的函数
CREATE OR REPLACE FUNCTION get_partitioned_table_rls_status(
    parent_table_name text,
    schema_name text DEFAULT 'public'
)
RETURNS TABLE(
    table_name text,
    table_type text,
    rls_enabled boolean,
    policy_count integer
) AS $$
BEGIN
    RETURN QUERY
    WITH partition_info AS (
        SELECT
            parent_table_name as tname,
            'parent' as ttype
        UNION ALL
        SELECT
            pt.tablename as tname,
            'partition' as ttype
        FROM pg_tables pt
        WHERE pt.schemaname = schema_name
        AND EXISTS (
            SELECT 1 FROM pg_inherits i
            JOIN pg_class parent ON parent.oid = i.inhparent
            JOIN pg_class child ON child.oid = i.inhrelid
            JOIN pg_namespace n ON n.oid = parent.relnamespace
            WHERE parent.relname = parent_table_name
            AND child.relname = pt.tablename
            AND n.nspname = schema_name
        )
    )
    SELECT
        pi.tname,
        pi.ttype,
        COALESCE(c.relrowsecurity, false) as rls_enabled,
        COALESCE(policy_count.cnt, 0) as policy_count
    FROM partition_info pi
    LEFT JOIN pg_class c ON c.relname = pi.tname
    LEFT JOIN pg_namespace n ON n.oid = c.relnamespace AND n.nspname = schema_name
    LEFT JOIN (
        SELECT
            pol.tablename,
            COUNT(*) as cnt
        FROM pg_policies pol
        WHERE pol.schemaname = schema_name
        GROUP BY pol.tablename
    ) policy_count ON policy_count.tablename = pi.tname
    ORDER BY pi.ttype, pi.tname;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 3. 创建RLS审计表（可选）
CREATE TABLE IF NOT EXISTS rls_audit_log (
    id SERIAL PRIMARY KEY,
    user_id text,
    access_mode text,
    countries text,
    user_country text,
    table_name text,
    operation text,
    timestamp timestamp DEFAULT CURRENT_TIMESTAMP
);

-- 创建索引
CREATE INDEX IF NOT EXISTS idx_rls_audit_user_id ON rls_audit_log (user_id);
CREATE INDEX IF NOT EXISTS idx_rls_audit_timestamp ON rls_audit_log (timestamp);

-- 4. 创建审计触发器函数（可选）
CREATE OR REPLACE FUNCTION log_rls_usage_enhanced()
RETURNS trigger AS $$
BEGIN
    INSERT INTO rls_audit_log (
        user_id,
        access_mode,
        countries,
        user_country,
        table_name,
        operation
    ) VALUES (
        current_setting('app.user_id', true),
        current_setting('app.access_mode', true),
        current_setting('app.countries', true),
        current_setting('app.user_country', true),
        TG_TABLE_NAME,
        TG_OP
    );

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    ELSE
        RETURN NEW;
    END IF;
EXCEPTION
    WHEN OTHERS THEN
        -- 审计失败不应该影响业务操作
        RAISE WARNING 'RLS audit logging failed: %', SQLERRM;
        IF TG_OP = 'DELETE' THEN
            RETURN OLD;
        ELSE
            RETURN NEW;
        END IF;
END;
$$ LANGUAGE plpgsql;

-- 5. 应用增强RLS策略到示例表
-- 注意：根据实际表名调整
-- SELECT create_enhanced_country_rls_policy('business_data');
-- SELECT create_enhanced_country_rls_policy('user_data');
-- SELECT create_enhanced_country_rls_policy('transaction_data');

-- 6. 应用审计触发器到示例表
-- CREATE TRIGGER business_data_rls_audit_enhanced
--     AFTER INSERT OR UPDATE OR DELETE ON business_data
--     FOR EACH ROW EXECUTE FUNCTION log_rls_usage_enhanced();


-- 7. 创建RLS状态检查函数
CREATE OR REPLACE FUNCTION get_rls_status()
RETURNS table(
    user_id text,
    access_mode text,
    countries text,
    user_country text
) AS $$
BEGIN
    RETURN QUERY SELECT
        current_setting('app.user_id', true)::text,
        current_setting('app.access_mode', true)::text,
        current_setting('app.countries', true)::text,
        current_setting('app.user_country', true)::text;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 8. 使用示例和说明
/*
使用示例：

-- 设置会话变量
SET app.user_id = 'user123';
SET app.access_mode = 'restricted';
SET app.countries = 'CN,RU';
SET app.user_country = 'US';

-- 应用RLS策略到表（使用默认schema）
SELECT create_enhanced_country_rls_policy('business_data', 'country_code');

-- 应用RLS策略到特定schema的表
SELECT create_enhanced_country_rls_policy('business_data', 'country_code', 'my_schema');

-- 检查当前RLS状态
SELECT * FROM get_rls_status();

-- 测试访问控制
SELECT check_country_access_enhanced('US'); -- 应该返回 true (不在限制列表中)
SELECT check_country_access_enhanced('CN'); -- 应该返回 false (在限制列表中)
*/

/*
分区表RLS使用示例：

-- 1. 分区表已创建（business_data及其分区��

-- 2. 设置会话变量
SET app.user_id = 'user123';
SET app.access_mode = 'restricted';
SET app.countries = 'CN,RU';
SET app.user_country = 'US';

-- 3. 应用RLS策略到分区表（会自动处理所有分区）
SELECT create_enhanced_country_rls_policy('business_data', 'country_code', 'public');

-- 4. 或者使用专门的分区表管理函数
SELECT manage_partitioned_table_rls('business_data', 'enable', 'country_code', 'public');

-- 5. 查看分区��RLS状态
SELECT * FROM get_partitioned_table_rls_status('business_data', 'public');

-- 6. 禁用分区表的RLS
SELECT manage_partitioned_table_rls('business_data', 'disable', 'country_code', 'public');

-- 7. 检查当前RLS配置状态
SELECT * FROM get_rls_status();

-- 8. 跨schema示例
-- 应用RLS到不同schema的表
SELECT create_enhanced_country_rls_policy('user_data', 'country_code', 'user_schema');
SELECT create_enhanced_country_rls_policy('audit_data', 'country_code', 'audit_schema');

-- 查看不同schema的RLS状态
SELECT * FROM get_partitioned_table_rls_status('business_data', 'business_schema');
*/


-- 9. SqlSugar ORM 集成支持函数
CREATE OR REPLACE FUNCTION set_rls_session_variables(
    p_user_id text,
    p_access_mode text,
    p_countries text,
    p_user_country text
)
RETURNS void AS $$
BEGIN
    -- 设置RLS会话变量
    PERFORM set_config('app.user_id', COALESCE(p_user_id, ''), true);
    PERFORM set_config('app.access_mode', COALESCE(p_access_mode, ''), true);
    PERFORM set_config('app.countries', COALESCE(p_countries, ''), true);
    PERFORM set_config('app.user_country', COALESCE(p_user_country, ''), true);

    RAISE DEBUG 'RLS session variables set for user: %', p_user_id;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 10. 清理RLS会话变量函数
CREATE OR REPLACE FUNCTION clear_rls_session_variables()
RETURNS void AS $$
BEGIN
    -- 清理RLS会话变量
    PERFORM set_config('app.user_id', '', true);
    PERFORM set_config('app.access_mode', '', true);
    PERFORM set_config('app.countries', '', true);
    PERFORM set_config('app.user_country', '', true);

    RAISE DEBUG 'RLS session variables cleared';
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 11. 批量设置RLS会话变量的便捷函数
CREATE OR REPLACE FUNCTION setup_rls_for_user(user_json jsonb)
RETURNS void AS $$
DECLARE
    user_id_val text;
    access_mode_val text;
    countries_val text;
    user_country_val text;
BEGIN
    -- 从JSON中提取用户信息
    user_id_val := user_json->>'userId';
    access_mode_val := user_json->>'accessMode';
    user_country_val := user_json->>'userCountry';

    -- 处理countries数组
    countries_val := (
        SELECT string_agg(value::text, ',')
        FROM jsonb_array_elements_text(user_json->'countries')
    );

    -- 设置会话变量
    PERFORM set_rls_session_variables(
        user_id_val,
        access_mode_val,
        countries_val,
        user_country_val
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 12. 事务级别的RLS管理函数
CREATE OR REPLACE FUNCTION execute_with_rls(
    user_json jsonb,
    sql_command text
)
RETURNS void AS $$
BEGIN
    -- 设置RLS会话变量
    PERFORM setup_rls_for_user(user_json);

    -- 执行SQL命令
    EXECUTE sql_command;

    -- 注意：在事务结束时会话变量会自动清理
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- 13. 创建RLS会话状态视图
CREATE OR REPLACE VIEW rls_session_status AS
SELECT
    current_setting('app.user_id', true) as user_id,
    current_setting('app.access_mode', true) as access_mode,
    current_setting('app.countries', true) as countries,
    current_setting('app.user_country', true) as user_country,
    CASE
        WHEN current_setting('app.access_mode', true) != '' THEN true
        ELSE false
    END as rls_active,
    current_timestamp as check_time;

-- 14. 测试RLS配置的函数
CREATE OR REPLACE FUNCTION test_rls_configuration(
    test_user_json jsonb,
    test_countries text[] DEFAULT ARRAY['US', 'CN', 'DE', 'JP']
)
RETURNS TABLE(
    test_country text,
    access_allowed boolean,
    reason text
) AS $$
DECLARE
    country text;
BEGIN
    -- 设置测试用户的RLS会话
    PERFORM setup_rls_for_user(test_user_json);

    -- 测试每个国家的访问权限
    FOREACH country IN ARRAY test_countries
    LOOP
        RETURN QUERY SELECT
            country as test_country,
            check_country_access_enhanced(country) as access_allowed,
            CASE
                WHEN check_country_access_enhanced(country) THEN 'Access granted'
                ELSE 'Access denied'
            END as reason;
    END LOOP;

    -- 清理测试会话
    PERFORM clear_rls_session_variables();
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;


/*
SqlSugar ORM 集成使用示例：

-- 1. 设置用户会话变量（通过SqlSugar调用）
SELECT set_rls_session_variables('user123', 'restricted', 'CN,RU', 'US');

-- 2. 使用JSON方式设置用户信息
SELECT setup_rls_for_user('{
    "userId": "user123",
    "accessMode": "restricted",
    "countries": ["CN", "RU"],
    "userCountry": "US"
}'::jsonb);

-- 3. 检查当前RLS状态
SELECT * FROM rls_session_status;

-- 4. 测试RLS配置
SELECT * FROM test_rls_configuration('{
    "userId": "user123",
    "accessMode": "restricted",
    "countries": ["CN", "RU"],
    "userCountry": "US"
}'::jsonb);

-- 5. 清理会话变量
SELECT clear_rls_session_variables();

-- 6. SqlSugar事务中的使用模式：
BEGIN;
    -- C# 代码会调用: SELECT setup_rls_for_user(@userJson);
    -- 然后执行业务SQL查询，RLS会自动生效
    SELECT * FROM business_data WHERE sensitive_column LIKE '%test%';
    -- 事务结束时会话变量自动清理
COMMIT;

-- 7. 测试分区表RLS
-- 插入测试数据
INSERT INTO business_data (country_code, sensitive_column, other_column) VALUES
('US', 'US sensitive data', 'US other data'),
('CN', 'CN sensitive data', 'CN other data'),
('DE', 'DE sensitive data', 'DE other data');

-- 设置限制模式用户（禁止访问CN和RU）
SELECT setup_rls_for_user('{
    "userId": "user123",
    "accessMode": "restricted",
    "countries": ["CN", "RU"],
    "userCountry": "US"
}'::jsonb);

-- 查询数据（应该只返回US和DE的数据）
SELECT * FROM business_data;

-- 清理
SELECT clear_rls_session_variables();

.NET Core SqlSugar 集成的事务管理模式：

1. 在事务开始时自动调用 setup_rls_for_user()
2. 执行业务SQL操作，RLS自动生效
3. 事务提交或回滚时，会话变量自动清理
4. 支持嵌套事务和保存点

C# 示例调用：
```csharp
await _transactionManager.ExecuteInTransactionAsync(async db =>
{
    // SqlSugar 会自动调用 setup_rls_for_user()
    var data = await db.Queryable<BusinessData>()
        .Where(x => x.SensitiveColumn.Contains("test"))
        .ToListAsync();
    return data;
});
```

性能优化建议：
1. 使用连接池减少连接开销
2. RLS会话变量设置只在事务开始时执行一次
3. 利用PostgreSQL分区裁剪优化查询性能
4. 合理使用SqlSugar的查询缓存
*/
