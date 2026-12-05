package com.v2ray.ang.util

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Распознавание XDRIVE в JSON-профилях: от него зависит, оставит ли пинг mux.
 * Без mux Xray не загружает XDRIVE и пинг падает с «the xdrive transport needs "mux"».
 */
class CustomConfigUtilXDriveTest {

    private fun outbound(network: String?): JsonObject {
        val stream = if (network == null) "" else """, "streamSettings": { "network": "$network", "security": "none" }"""
        return JsonParser.parseString("""{ "tag": "proxy", "protocol": "vless"$stream }""").asJsonObject
    }

    @Test
    fun xdriveOutboundIsRecognised() {
        assertTrue(CustomConfigUtil.isXDriveOutbound(outbound("xdrive")))
        assertTrue(CustomConfigUtil.isXDriveOutbound(outbound("XDRIVE")))

        assertFalse(CustomConfigUtil.isXDriveOutbound(outbound("tcp")))
        assertFalse(CustomConfigUtil.isXDriveOutbound(outbound("xhttp")))
        assertFalse(CustomConfigUtil.isXDriveOutbound(outbound(null)))
        assertFalse(CustomConfigUtil.isXDriveOutbound(null))
    }

    @Test
    fun anyXDriveOutboundMarksTheConfig() {
        val mixed = JsonArray().apply {
            add(outbound("tcp"))
            add(outbound("xdrive"))
            add(JsonParser.parseString("""{ "tag": "direct", "protocol": "freedom" }"""))
        }
        assertTrue(CustomConfigUtil.hasXDriveOutbound(mixed))

        val plain = JsonArray().apply { add(outbound("tcp")) }
        assertFalse(CustomConfigUtil.hasXDriveOutbound(plain))
        assertFalse(CustomConfigUtil.hasXDriveOutbound(JsonArray()))
        assertFalse(CustomConfigUtil.hasXDriveOutbound(null))
    }
}
