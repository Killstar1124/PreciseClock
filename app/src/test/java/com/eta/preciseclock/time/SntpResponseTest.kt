package com.eta.preciseclock.time

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NTP 回包校验：请求 nonce 必须被服务器回显，且版本/模式/层级/来源都要对得上。
 * 这些条件以前只校验了地址与层级，迟到或伪造的包可能被当成本次应答。
 */
class SntpResponseTest {

    private val token = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88.toByte())

    /** 构造一份合法的 server 应答（LI=0, VN=4, Mode=4, stratum=2）。 */
    private fun response(
        originate: ByteArray = token,
        firstByte: Int = 0x24,
        stratum: Int = 2,
        length: Int = 48
    ): ByteArray = ByteArray(48).apply {
        this[0] = firstByte.toByte()
        this[1] = stratum.toByte()
        originate.copyInto(this, destinationOffset = 24)
        // receive / transmit 置成非零时间戳，避免被当成空时间
        for (i in 32..47) this[i] = 0x01
    }

    @Test
    fun matchingEcho_isAccepted() {
        assertTrue(SyncSupport.validResponse(response(), 48, sourceMatches = true, requestToken = token))
    }

    @Test
    fun mismatchedOriginate_isRejected() {
        val stale = response(originate = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        assertFalse(SyncSupport.validResponse(stale, 48, sourceMatches = true, requestToken = token))
    }

    @Test
    fun packetFromAnotherAddress_isRejected() {
        assertFalse(SyncSupport.validResponse(response(), 48, sourceMatches = false, requestToken = token))
    }

    @Test
    fun shortPacket_isRejected() {
        assertFalse(SyncSupport.validResponse(response(), 47, sourceMatches = true, requestToken = token))
    }

    @Test
    fun clientModePacket_isRejected() {
        // mode 3 = 客户端，说明这不是服务器应答
        assertFalse(SyncSupport.validResponse(response(firstByte = 0x23), 48, true, token))
    }

    @Test
    fun kissOfDeathStratum_isRejected() {
        // stratum 0 是 kiss-o'-death，必须换服务器而不是照抄时间
        assertFalse(SyncSupport.validResponse(response(stratum = 0), 48, true, token))
    }

    @Test
    fun leapIndicatorAlarm_isRejected() {
        // LI = 3 表示服务器未同步，时间不可信
        assertFalse(SyncSupport.validResponse(response(firstByte = 0xE4), 48, true, token))
    }

    @Test
    fun unsupportedVersion_isRejected() {
        // VN = 2
        assertFalse(SyncSupport.validResponse(response(firstByte = 0x14), 48, true, token))
    }

    @Test
    fun requestCarriesVersionModeAndToken() {
        val request = SyncSupport.makeRequest(token)
        assertTrue(request.size == 48)
        // VN=4, Mode=3
        assertTrue(request[0].toInt() == 0x23)
        assertArrayEquals(token, request.copyOfRange(40, 48))
        // 其余字节应为 0，避免误带上一次的字段
        assertTrue(request.copyOfRange(1, 24).all { it.toInt() == 0 })
    }

    @Test(expected = IllegalArgumentException::class)
    fun allZeroToken_isRejectedByRequestBuilder() {
        // 全 0 的 originate 无法与「服务器没回显」区分，构造阶段就拦掉
        SyncSupport.makeRequest(ByteArray(8))
    }
}
