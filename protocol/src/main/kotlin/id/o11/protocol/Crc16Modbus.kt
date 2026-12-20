package id.o11.protocol

/** CRC-16/MODBUS (poly 0xA001 reflected, init 0xFFFF). Check value for ASCII "123456789" is 0x4B37. */
object Crc16Modbus {
    fun crc(data: ByteArray, offset: Int = 0, length: Int = data.size): Int {
        var crc = 0xFFFF
        for (i in offset until offset + length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) {
                crc = if (crc and 1 != 0) (crc shr 1) xor 0xA001 else crc shr 1
            }
        }
        return crc and 0xFFFF
    }
}
