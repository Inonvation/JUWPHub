package edu.jxslu.schedule.data.qzxy

/**
 * 趣智校园接口配置（DESIGN §4.30）。
 *
 * 域名沿用 `https://v3-api.china-qzxy.cn/`。
 *
 * 2026-12-16 起服务端拦截旧蓝牙接口的 Android 分支（`-1 系统版本错误`）。官方 Android 6.5.31
 * 改走 `/order/bluetooth/app/...` 新接口，签名切到 `signParams1` 新盐，开阀与清除数据改为
 * 服务端签发的完整线上帧。仅把旧接口的 `phoneSystem` 改成 ios 只是临时兼容；
 * 现在直接对齐官方 6.5.31，不再依赖 iOS 白名单。
 */
object QzxyApiConfig {
    const val BASE_URL = "https://v3-api.china-qzxy.cn/"
    const val VERSION = "6.5.31"
    const val PHONE_SYSTEM = "android"

    /** 登录后所有接口都要带的配置头（缺 `Config-Keys` 时结算可能回 226 加密校验失败）。 */
    const val CONFIG_KEYS =
        "module_list,advertise_type,question_list,service_phone_list," +
            "banner_list_app,activity_list_app,aliCard_popup_config"

    /** 认证请求的配置头；未登录（登录/发码）时不带。 */
    fun configHeaders(projectId: String?): Map<String, String> =
        if (projectId.isNullOrBlank()) {
            emptyMap()
        } else {
            mapOf("Config-Project" to projectId, "Config-Keys" to CONFIG_KEYS)
        }

    /** 蓝牙设备广播名前缀，扫描过滤用（官方水控设备形如 `KLCXKJ-Water,G,490067305242`）。 */
    const val BLE_NAME_PREFIX = "KLCXKJ"

    /**
     * Microchip/ISSC 透传服务的 UUID。
     *
     * 设备广播里不一定带名字（部分手机/系统会截断或隐藏 deviceName），
     * 但服务 UUID 通常还在广播包里；扫描时名字前缀与服务 UUID 二者命中其一即可。
     */
    const val BLE_SERVICE_UUID = "49535343-fe7d-4ae5-8fa9-9fafd205e455"

}
