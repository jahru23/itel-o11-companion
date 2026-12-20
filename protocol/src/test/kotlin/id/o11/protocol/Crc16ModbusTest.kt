package id.o11.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class Crc16ModbusTest {
    @Test
    fun knownCheckValue() {
        val crc = Crc16Modbus.crc("123456789".toByteArray(Charsets.US_ASCII))
        assertEquals(0x4B37, crc)
    }

    @Test
    fun emptyInputIsInitValue() {
        assertEquals(0xFFFF, Crc16Modbus.crc(ByteArray(0)))
    }
}
