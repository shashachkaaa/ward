package com.ward.desktop

import android.content.Context
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.v2ray.ang.core.CoreConfigManager
import com.v2ray.ang.handler.AngConfigManager
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.util.CustomConfigUtil
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Проверка пинга JSON-профилей с транспортом XDRIVE.
 *
 * Xray не загружает XDRIVE без mux, а тестовый конфиг пинга mux вырезал - и каждый
 * такой профиль падал с «the xdrive transport needs "mux" enabled».
 */
class XDrivePingTest {

    companion object {
        private const val SUB_ID = "sub-xdrive"

        init {
            System.setProperty("ward.dataDir", Files.createTempDirectory("ward-test").toString())
        }

        /** Один профиль из JSON-подписки панели, как его отдаёт Remnawave. */
        private fun profile(remarks: String, stream: String): String = """
            {
              "remarks": "$remarks",
              "inbounds": [{ "tag": "socks", "port": 10808, "listen": "127.0.0.1", "protocol": "socks",
                             "settings": { "udp": true, "auth": "noauth" } }],
              "outbounds": [
                {
                  "tag": "proxy",
                  "protocol": "vless",
                  "settings": { "vnext": [{ "address": "panel.example.com", "port": 443,
                    "users": [{ "id": "a3482e88-686a-4a58-8126-99c9df64b7bf", "encryption": "none", "flow": "" }] }] },
                  "streamSettings": $stream,
                  "mux": { "enabled": true }
                },
                { "tag": "direct", "protocol": "freedom" },
                { "tag": "block", "protocol": "blackhole" }
              ],
              "routing": { "rules": [] }
            }
        """.trimIndent()

        private val XDRIVE_STREAM = """
            { "network": "xdrive", "security": "none",
              "xdriveSettings": { "service": "s3", "remoteFolder": "node1", "secrets": ["a", "b"],
                                  "s3": { "endpoint": "https://s3.example.com", "region": "r", "bucket": "b" } } }
        """.trimIndent()

        private const val TCP_STREAM = """{ "network": "tcp", "security": "none" }"""
    }

    private var selectedBefore: String? = null

    @BeforeTest
    fun init() {
        // Пути читаются лениво - свойство выше успевает раньше
        DesktopPaths.dataDir
        selectedBefore = MmkvManager.getSelectServer()
    }

    @AfterTest
    fun cleanUp() {
        // Хранилище у тестов общее: импорт выбирает свой профиль, и соседние тесты
        // получили бы XDRIVE вместо собственного сервера
        MmkvManager.removeServerViaSubid(SUB_ID)
        selectedBefore?.let { MmkvManager.setSelectServer(it) } ?: MmkvManager.clearSelectServer()
    }

    private fun speedtestProxy(remarks: String): JsonObject {
        val guid = MmkvManager.decodeServerList(SUB_ID)
            .first { MmkvManager.decodeServerConfig(it)?.remarks == remarks }
        val result = CoreConfigManager.getV2rayConfig4Speedtest(Context.app, guid)
        assertTrue(result.status, "тестовый конфиг должен собраться: ${result.errorMessage}")
        val outbounds = JsonParser.parseString(result.content).asJsonObject.getAsJsonArray("outbounds")
        return outbounds.map { it.asJsonObject }.first { it["protocol"].asString == "vless" }
    }

    @Test
    fun speedtestKeepsMuxOnlyForXDrive() {
        val body = "[" + profile("XDRIVE", XDRIVE_STREAM) + "," + profile("Plain", TCP_STREAM) + "]"
        val result = AngConfigManager.importBatchConfig(body, SUB_ID, false)
        assertEquals(2, result.count, "оба профиля должны импортироваться")

        val xdrive = speedtestProxy("XDRIVE")
        val mux = assertNotNull(xdrive.getAsJsonObject("mux"), "без mux Xray не загрузит XDRIVE")
        assertTrue(mux["enabled"].asBoolean)

        // Для остальных профилей mux по-прежнему убирается: он только замедляет замер
        assertNull(speedtestProxy("Plain")["mux"])
    }

    @Test
    fun xdriveOutboundIsRecognised() {
        val xdrive = JsonParser.parseString("""{ "streamSettings": $XDRIVE_STREAM }""").asJsonObject
        val tcp = JsonParser.parseString("""{ "streamSettings": $TCP_STREAM }""").asJsonObject

        assertTrue(CustomConfigUtil.isXDriveOutbound(xdrive))
        assertFalse(CustomConfigUtil.isXDriveOutbound(tcp))
        assertFalse(CustomConfigUtil.isXDriveOutbound(JsonObject()))
        assertFalse(CustomConfigUtil.isXDriveOutbound(null))

        val both = com.google.gson.JsonArray().apply { add(tcp); add(xdrive) }
        assertTrue(CustomConfigUtil.hasXDriveOutbound(both))
        assertFalse(CustomConfigUtil.hasXDriveOutbound(com.google.gson.JsonArray().apply { add(tcp) }))
        assertFalse(CustomConfigUtil.hasXDriveOutbound(null))
    }
}
