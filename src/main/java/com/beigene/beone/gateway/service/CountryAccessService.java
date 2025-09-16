package com.beigene.beone.gateway.service;

import com.beigene.beone.gateway.config.CountryAllowedConfigProperties;
import com.beigene.beone.gateway.webclient.UserResponse;
import com.beigene.beone.gateway.webclient.YesNoEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CountryAccessService {

    private final CountryAllowedConfigProperties countryConfig;

    // Access control modes
    public enum AccessMode {
        RESTRICTED,  // 限制模式：计算出的国家列表为可访问的国家
        ALLOWED,     // 允许模式：计算出的国家列表为可访问的国家
        USER_ONLY,   // 仅用户国家模式：计算出的国家列表只包含用户自己的国家
        EMPTY        // 空模式：计算出的国家列表为空
    }

    // ISO 3166-1 alpha-2 标准国家代码完整列表
    private static final List<String> ALL_COUNTRIES = Arrays.asList(
        // A - 以A��头的国家和地区
        "AD", // 安道尔 (Andorra)
        "AE", // 阿拉伯联合酋长国 (United Arab Emirates)
        "AF", // 阿富汗 (Afghanistan)
        "AG", // 安提瓜和巴布达 (Antigua and Barbuda)
        "AI", // 安圭拉 (Anguilla)
        "AL", // 阿尔巴��亚 (Albania)
        "AM", // 亚美尼亚 (Armenia)
        "AO", // 安哥拉 (Angola)
        "AQ", // 南极洲 (Antarctica)
        "AR", // 阿根廷 (Argentina)
        "AS", // 美属萨摩亚 (American Samoa)
        "AT", // 奥地利 (Austria)
        "AU", // 澳大利亚 (Australia)
        "AW", // 阿鲁巴 (Aruba)
        "AX", // 奥兰群岛 (Åland Islands)
        "AZ", // 阿塞拜疆 (Azerbaijan)

        // B - 以B开头的国家和地区
        "BA", // 波斯尼亚和黑塞哥维那 (Bosnia and Herzegovina)
        "BB", // 巴巴多斯 (Barbados)
        "BD", // 孟加拉国 (Bangladesh)
        "BE", // 比利时 (Belgium)
        "BF", // 布基纳法索 (Burkina Faso)
        "BG", // 保加利亚 (Bulgaria)
        "BH", // 巴林 (Bahrain)
        "BI", // 布隆迪 (Burundi)
        "BJ", // 贝宁 (Benin)
        "BL", // 圣巴泰勒米 (Saint Barthélemy)
        "BM", // 百慕大 (Bermuda)
        "BN", // 文莱 (Brunei)
        "BO", // 玻利维亚 (Bolivia)
        "BQ", // 博奈尔、圣尤斯特歇斯和萨巴 (Bonaire, Sint Eustatius and Saba)
        "BR", // 巴西 (Brazil)
        "BS", // 巴哈马 (Bahamas)
        "BT", // 不丹 (Bhutan)
        "BV", // 布韦岛 (Bouvet Island)
        "BW", // 博茨瓦纳 (Botswana)
        "BY", // 白俄罗斯 (Belarus)
        "BZ", // 伯利兹 (Belize)

        // C - 以C开头的国家和地区
        "CA", // 加拿大 (Canada)
        "CC", // 科科斯（基林）群岛 (Cocos (Keeling) Islands)
        "CD", // 刚果民主共和国 (Congo, Democratic Republic of the)
        "CF", // 中非共和国 (Central African Republic)
        "CG", // 刚果共和国 (Congo)
        "CH", // 瑞士 (Switzerland)
        "CI", // 科特迪瓦 (C��te d'Ivoire)
        "CK", // 库克群岛 (Cook Islands)
        "CL", // 智利 (Chile)
        "CM", // 喀麦隆 (Cameroon)
        "CN", // 中国 (China)
        "CO", // 哥伦比亚 (Colombia)
        "CR", // 哥斯达黎加 (Costa Rica)
        "CU", // 古巴 (Cuba)
        "CV", // 佛得角 (Cape Verde)
        "CW", // 库拉索 (Curaçao)
        "CX", // 圣诞岛 (Christmas Island)
        "CY", // 塞浦路斯 (Cyprus)
        "CZ", // 捷克 (Czech Republic)

        // D - 以D开头的国家和地区
        "DE", // 德国 (Germany)
        "DJ", // 吉��提 (Djibouti)
        "DK", // 丹麦 (Denmark)
        "DM", // 多米尼克 (Dominica)
        "DO", // 多米尼加共和国 (Dominican Republic)
        "DZ", // 阿尔及利亚 (Algeria)

        // E - 以E开头的国家和地区
        "EC", // 厄瓜多尔 (Ecuador)
        "EE", // 爱沙尼亚 (Estonia)
        "EG", // 埃及 (Egypt)
        "EH", // 西撒哈拉 (Western Sahara)
        "ER", // 厄立特里亚 (Eritrea)
        "ES", // 西班牙 (Spain)
        "ET", // 埃塞俄比亚 (Ethiopia)

        // F - 以F开头的国家和地区
        "FI", // 芬兰 (Finland)
        "FJ", // 斐济 (Fiji)
        "FK", // 福克兰群岛 (Falkland Islands)
        "FM", // 密克罗尼西亚联邦 (Micronesia, Federated States of)
        "FO", // 法罗群岛 (Faroe Islands)
        "FR", // 法国 (France)

        // G - 以G开头的国家和地区
        "GA", // 加蓬 (Gabon)
        "GB", // 英国 (United Kingdom)
        "GD", // 格林纳达 (Grenada)
        "GE", // 格鲁吉亚 (Georgia)
        "GF", // 法属圭亚那 (French Guiana)
        "GG", // 根西岛 (Guernsey)
        "GH", // 加纳 (Ghana)
        "GI", // 直布罗陀 (Gibraltar)
        "GL", // 格陵兰 (Greenland)
        "GM", // 冈比亚 (Gambia)
        "GN", // 几内亚 (Guinea)
        "GP", // 瓜德罗普 (Guadeloupe)
        "GQ", // 赤道几内亚 (Equatorial Guinea)
        "GR", // 希腊 (Greece)
        "GS", // 南乔治亚和南桑威奇群岛 (South Georgia and the South Sandwich Islands)
        "GT", // 危地马拉 (Guatemala)
        "GU", // 关岛 (Guam)
        "GW", // 几内亚比绍 (Guinea-Bissau)
        "GY", // 圭亚那 (Guyana)

        // H - 以H开头的国家和地区
        "HK", // 香港 (Hong Kong)
        "HM", // 赫德岛和麦克唐纳群岛 (Heard Island and McDonald Islands)
        "HN", // 洪都拉斯 (Honduras)
        "HR", // 克罗地亚 (Croatia)
        "HT", // 海地 (Haiti)
        "HU", // 匈牙利 (Hungary)

        // I - 以I开头的国家和地区
        "ID", // 印度尼西亚 (Indonesia)
        "IE", // 爱尔兰 (Ireland)
        "IL", // 以色列 (Israel)
        "IM", // 马恩岛 (Isle of Man)
        "IN", // 印度 (India)
        "IO", // 英属印���洋领地 (British Indian Ocean Territory)
        "IQ", // 伊拉克 (Iraq)
        "IR", // 伊朗 (Iran)
        "IS", // 冰岛 (Iceland)
        "IT", // 意大利 (Italy)

        // J - 以J开头的国家和地区
        "JE", // 泽西岛 (Jersey)
        "JM", // 牙买加 (Jamaica)
        "JO", // 约旦 (Jordan)
        "JP", // 日本 (Japan)

        // K - 以K开头的国家和地区
        "KE", // 肯尼亚 (Kenya)
        "KG", // 吉尔吉斯斯坦 (Kyrgyzstan)
        "KH", // 柬埔寨 (Cambodia)
        "KI", // 基里巴斯 (Kiribati)
        "KM", // 科摩罗 (Comoros)
        "KN", // 圣基茨和尼维斯 (Saint Kitts and Nevis)
        "KP", // 朝鲜 (Korea, Democratic People's Republic of)
        "KR", // 韩国 (Korea, Republic of)
        "KW", // 科威特 (Kuwait)
        "KY", // 开曼群岛 (Cayman Islands)
        "KZ", // 哈萨克斯坦 (Kazakhstan)

        // L - 以L开头的国家和地区
        "LA", // 老挝 (Laos)
        "LB", // 黎巴嫩 (Lebanon)
        "LC", // 圣卢西亚 (Saint Lucia)
        "LI", // 列支敦士登 (Liechtenstein)
        "LK", // 斯里兰卡 (Sri Lanka)
        "LR", // 利比里亚 (Liberia)
        "LS", // 莱索托 (Lesotho)
        "LT", // 立陶宛 (Lithuania)
        "LU", // ��森堡 (Luxembourg)
        "LV", // 拉脱维亚 (Latvia)
        "LY", // 利比亚 (Libya)

        // M - 以M开头的国家和地区
        "MA", // 摩洛哥 (Morocco)
        "MC", // 摩纳哥 (Monaco)
        "MD", // 摩尔多瓦 (Moldova)
        "ME", // 黑山 (Montenegro)
        "MF", // 法属圣马丁 (Saint Martin (French part))
        "MG", // 马达加斯加 (Madagascar)
        "MH", // 马绍尔群岛 (Marshall Islands)
        "MK", // 北马其顿 (North Macedonia)
        "ML", // 马里 (Mali)
        "MM", // 缅甸 (Myanmar)
        "MN", // ���古 (Mongolia)
        "MO", // 澳门 (Macao)
        "MP", // 北马里亚纳群岛 (Northern Mariana Islands)
        "MQ", // 马提尼克 (Martinique)
        "MR", // 毛里塔尼亚 (Mauritania)
        "MS", // 蒙特塞拉特 (Montserrat)
        "MT", // 马耳他 (Malta)
        "MU", // 毛里求斯 (Mauritius)
        "MV", // 马尔代夫 (Maldives)
        "MW", // 马拉维 (Malawi)
        "MX", // 墨西哥 (Mexico)
        "MY", // 马来西亚 (Malaysia)
        "MZ", // 莫桑比克 (Mozambique)

        // N - 以N开头的国家和地区
        "NA", // 纳米比亚 (Namibia)
        "NC", // 新喀里多尼亚 (New Caledonia)
        "NE", // 尼日尔 (Niger)
        "NF", // 诺福克岛 (Norfolk Island)
        "NG", // 尼日利亚 (Nigeria)
        "NI", // 尼加拉瓜 (Nicaragua)
        "NL", // 荷兰 (Netherlands)
        "NO", // 挪威 (Norway)
        "NP", // 尼泊尔 (Nepal)
        "NR", // 瑙鲁 (Nauru)
        "NU", // 纽埃 (Niue)
        "NZ", // 新西兰 (New Zealand)

        // O - 以O开头的国家和地区
        "OM", // 阿曼 (Oman)

        // P - 以P开头的国家和地区
        "PA", // 巴拿马 (Panama)
        "PE", // 秘鲁 (Peru)
        "PF", // 法属波利尼西亚 (French Polynesia)
        "PG", // 巴布亚新几内亚 (Papua New Guinea)
        "PH", // 菲律宾 (Philippines)
        "PK", // 巴基斯坦 (Pakistan)
        "PL", // 波兰 (Poland)
        "PM", // 圣皮埃尔和密克隆 (Saint Pierre and Miquelon)
        "PN", // 皮特凯恩 (Pitcairn)
        "PR", // 波多黎各 (Puerto Rico)
        "PS", // 巴勒斯坦 (Palestine, State of)
        "PT", // 葡萄牙 (Portugal)
        "PW", // 帕劳 (Palau)
        "PY", // 巴拉圭 (Paraguay)

        // Q - 以Q开头的国家和地区
        "QA", // ��塔尔 (Qatar)

        // R - 以R开头的国家和地区
        "RE", // 留尼汪 (Réunion)
        "RO", // 罗马尼亚 (Romania)
        "RS", // 塞尔维亚 (Serbia)
        "RU", // 俄罗斯 (Russia)
        "RW", // 卢旺达 (Rwanda)

        // S - 以S开头的国家和地区
        "SA", // 沙特阿拉伯 (Saudi Arabia)
        "SB", // 所罗门群岛 (Solomon Islands)
        "SC", // 塞舌尔 (Seychelles)
        "SD", // 苏丹 (Sudan)
        "SE", // 瑞典 (Sweden)
        "SG", // 新加坡 (Singapore)
        "SH", // 圣赫勒拿、阿森松和特里斯坦达库尼亚 (Saint Helena, Ascension and Tristan da Cunha)
        "SI", // 斯洛文尼亚 (Slovenia)
        "SJ", // 斯瓦尔巴和扬马延 (Svalbard and Jan Mayen)
        "SK", // 斯洛伐克 (Slovakia)
        "SL", // 塞拉利昂 (Sierra Leone)
        "SM", // 圣马力诺 (San Marino)
        "SN", // 塞内加尔 (Senegal)
        "SO", // 索马里 (Somalia)
        "SR", // 苏里南 (Suriname)
        "SS", // 南苏丹 (South Sudan)
        "ST", // 圣多美和普林西比 (Sao Tome and Principe)
        "SV", // 萨尔瓦多 (El Salvador)
        "SX", // 荷属圣马丁 (Sint Maarten (Dutch part))
        "SY", // 叙利亚 (Syria)
        "SZ", // 斯威士兰 (Eswatini)

        // T - 以T开头的国家和地区
        "TC", // 特克斯和凯科斯群岛 (Turks and Caicos Islands)
        "TD", // 乍得 (Chad)
        "TF", // 法属南部领地 (French Southern Territories)
        "TG", // 多哥 (Togo)
        "TH", // 泰国 (Thailand)
        "TJ", // 塔吉克斯坦 (Tajikistan)
        "TK", // 托克劳 (Tokelau)
        "TL", // 东帝汶 (Timor-Leste)
        "TM", // 土库曼斯坦 (Turkmenistan)
        "TN", // 突尼斯 (Tunisia)
        "TO", // 汤加 (Tonga)
        "TR", // 土耳其 (Turkey)
        "TT", // 特立尼达和多巴哥 (Trinidad and Tobago)
        "TV", // 图瓦卢 (Tuvalu)
        "TW", // 台湾 (Taiwan)

        // U - 以U开头的国家和地区
        "UA", // 乌克兰 (Ukraine)
        "UG", // 乌干达 (Uganda)
        "UM", // 美国本土外小岛屿 (United States Minor Outlying Islands)
        "US", // 美国 (United States)
        "UY", // 乌拉圭 (Uruguay)
        "UZ", // 乌兹别克斯坦 (Uzbekistan)

        // V - 以V开头的国家和地区
        "VA", // 梵蒂冈 (Vatican City)
        "VC", // 圣文森特和格林纳丁斯 (Saint Vincent and the Grenadines)
        "VE", // 委内瑞拉 (Venezuela)
        "VG", // ���属维尔京群岛 (Virgin Islands, British)
        "VI", // 美属维尔京群岛 (Virgin Islands, U.S.)
        "VN", // 越南 (Vietnam)
        "VU", // 瓦努阿图 (Vanuatu)

        // W - 以W开头的国家和地区
        "WF", // 瓦利斯和富图纳 (Wallis and Futuna)
        "WS", // 萨摩亚 (Samoa)

        // Y - 以Y开头的国家和地区
        "YE", // 也门 (Yemen)
        "YT", // 马约特 (Mayotte)

        // Z - 以Z开头的��家和地区
        "ZA", // 南非 (South Africa)
        "ZM", // 赞比亚 (Zambia)
        "ZW"  // 津巴布韦 (Zimbabwe)
    );

    /**
     * 根据用户所在国家（UsageLocation）计算国家访问权限
     * 重构后的逻辑：先确定访问模式，再根据模式计算国家列表
     *
     * @param userResponse 用户响应对象，包含用户ID、所在国家和豁免标志
     * @return CountryAccessResult 包含访问模式和计算出的国家列表
     */
    public CountryAccessResult calculateCountryAccess(UserResponse userResponse) {
        String userId = userResponse.getUserId();
        String usageLocation = userResponse.getUsageLocation();
        YesNoEnum exemptFlag = userResponse.getExemptFlag();

        // 检查用户豁免标志
        if (exemptFlag == YesNoEnum.Y) {
            log.info("User {} has exempt flag set to Y, granting access to all countries", userId);
            return new CountryAccessResult(AccessMode.RESTRICTED, new HashSet<>());
        }

        if (!StringUtils.hasText(usageLocation)) {
            log.warn("User {} UsageLocation is empty, returning empty access", userId);
            return new CountryAccessResult(AccessMode.EMPTY, new HashSet<>());
        }

        String userCountry = usageLocation.toUpperCase();

        // 第一步：获取配置的限制信息
        Set<String> restrictedCountries = getRestrictedCountries(userCountry);

        // 第二步：根据限制信息确定访问模式
        AccessMode accessMode = determineAccessMode(restrictedCountries);

        // 第三步：根据访问模式计算最终的国家列表
        Set<String> countryList = calculateCountryList(userCountry, restrictedCountries, accessMode);

        log.debug("User from {} determined access mode: {}, final country list size: {}",
                  userCountry, accessMode, countryList.size());

        return new CountryAccessResult(accessMode, countryList);
    }

    /**
     * 确定访问控制模式
     * 基于配置的限制信息和优化策略来决定最终的访问模式
     */
    private AccessMode determineAccessMode(Set<String> restrictedCountries) {
        String defaultMode = countryConfig.getDefaultMode();

        if (restrictedCountries.isEmpty()) {
            // 没有特定限制时，使用配置的默认模��
            return parseAccessMode(defaultMode);
        }

        // 有限制时，根据限制国家的数量选择最优的传输模式
        // 如果限制的国家较少（<= 10个），使用限制模式（传输允许的国家列表）
        if (restrictedCountries.size() <= 10) {
            return AccessMode.RESTRICTED;
        } else {
            // 如果限制的国家很多，使用允许模式可能更高效
            return AccessMode.ALLOWED;
        }
    }

    /**
     * 根据访问模式计算最终的国家列表
     * 这个列表的含义完全取决于accessMode：
     * - RESTRICTED: 返回配置的拒绝国家列表
     * - ALLOWED: 返回用户可以访问的国家（所有国家减去拒绝国家）
     * - USER_ONLY: 用户自己的国家
     * - EMPTY: 空列表
     */
    private Set<String> calculateCountryList(String userCountry, Set<String> restrictedCountries, AccessMode accessMode) {
        return switch (accessMode) {
            case RESTRICTED -> calculateRestrictedCountriesForRestrictedMode(userCountry, restrictedCountries);
            case ALLOWED -> calculateAllowedCountriesForAllowedMode(userCountry, restrictedCountries);
            case USER_ONLY -> Collections.singleton(userCountry);
            default -> Collections.emptySet();
        };
    }

    /**
     * 限制模式：返回配置的拒绝国家列表
     * 在这种模式下，countryList字段存储的是用户不能访问的国家
     */
    private Set<String> calculateRestrictedCountriesForRestrictedMode(String userCountry, Set<String> restrictedCountries) {
        // 直接返回配置的限制国家列表
        restrictedCountries.remove(userCountry); // 确保不包含用户自己的国家
        return restrictedCountries;
    }

    /**
     * 允许模式：计算允许访问的国家列表（所有国家减去限制的国家）
     * 在这种模式下，countryList字段存储的是用户可以访问的国家
     */
    private Set<String> calculateAllowedCountriesForAllowedMode(String userCountry, Set<String> restrictedCountries) {
        Set<String> allowedCountries = new HashSet<>(ALL_COUNTRIES);
        allowedCountries.removeAll(restrictedCountries);

        // 确保用户可以访问自己的国家（除��明确在限制列表中）
        if (!restrictedCountries.contains(userCountry)) {
            allowedCountries.add(userCountry);
        }

        return allowedCountries;
    }


    /**
     * 获取用户国家的限制列表
     */
    private Set<String> getRestrictedCountries(String userCountry) {
        if (countryConfig.getRestrictions() == null) {
            return Collections.emptySet();
        }
        return countryConfig.getRestrictions().getOrDefault(userCountry, Collections.emptySet());
    }

    /**
     * 解析访问模式字符串
     */
    private AccessMode parseAccessMode(String mode) {
        if (!StringUtils.hasText(mode)) {
            return AccessMode.USER_ONLY;
        }

        try {
            return AccessMode.valueOf(mode.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid access mode: {}, using USER_ONLY as default", mode);
            return AccessMode.USER_ONLY;
        }
    }

    /**
     * 国家访问结果
     * 重构后的结果类：使用中性的字段��，含义由accessMode决定
     */
    @Getter
    @RequiredArgsConstructor
    public static class CountryAccessResult {
        private final AccessMode accessMode;

        /**
         * 中性的国家列表字段，具体含义取决于accessMode：
         * - RESTRICTED/ALLOWED: 可访问的国家列表
         * - USER_ONLY/NONE: 用户自己的国家
         * - EMPTY: 空列表
         * -- GETTER --
         *  获取国家列表的通用方法
         *  根据accessMode，这个列表可能代表：
         *  - 允许访问的国家（RESTRICTED/ALLOWED模式）
         *  - 用户自己的国家（USER_ONLY/NONE模式）
         *  - 空列表（EMPTY模式）

         */
        private final Set<String> countries;

        public static final CountryAccessResult EMPTY = new CountryAccessResult(AccessMode.EMPTY, Collections.emptySet());
    }
}
