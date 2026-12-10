package com.codepotro.borno.data.voice

import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PunctuationPackTest {

    private fun zipWith(entries: Map<String, ByteArray>): File {
        val zip = Files.createTempFile("punct-pack-test", ".zip").toFile()
        ZipOutputStream(zip.outputStream()).use { zout ->
            for ((name, bytes) in entries) {
                zout.putNextEntry(ZipEntry(name))
                zout.write(bytes)
                zout.closeEntry()
            }
        }
        return zip
    }

    @Test
    fun `not installed when pack dir missing`() {
        val base = Files.createTempDirectory("punct-pack-test").toFile()
        assertFalse(PunctuationPack.isInstalledIn(File(base, "punct-pack")))
    }

    @Test
    fun `zip with traversal entry is rejected and writes nothing outside`() {
        val base = Files.createTempDirectory("punct-pack-test").toFile()
        val zip = zipWith(mapOf("../evil.txt" to "x".toByteArray()))
        assertFalse(PunctuationPack.installFromZip(File(base, "punct-pack"), zip))
        assertFalse(File(base, "evil.txt").exists())
        assertFalse(PunctuationPack.isInstalledIn(File(base, "punct-pack")))
    }

    @Test
    fun `zip with wrong file sizes is rejected`() {
        val base = Files.createTempDirectory("punct-pack-test").toFile()
        val zip = zipWith(
            mapOf(
                "model.int8.onnx" to ByteArray(10),
                "vocab.json" to ByteArray(10),
                "NOTICE.txt" to ByteArray(10)
            )
        )
        assertFalse(PunctuationPack.installFromZip(File(base, "punct-pack"), zip))
        assertFalse(PunctuationPack.isInstalledIn(File(base, "punct-pack")))
    }

    @Test
    fun `zip missing a file is rejected`() {
        val base = Files.createTempDirectory("punct-pack-test").toFile()
        val zip = zipWith(mapOf("vocab.json" to ByteArray(4966)))
        assertFalse(PunctuationPack.installFromZip(File(base, "punct-pack"), zip))
    }
}
