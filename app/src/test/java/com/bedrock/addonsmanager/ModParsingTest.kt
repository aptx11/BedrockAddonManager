package com.bedrock.addonsmanager

import com.bedrock.addonsmanager.core.curseforge.CurseForgeClient
import com.bedrock.addonsmanager.data.source.ContentArchive
import com.bedrock.addonsmanager.data.source.ContentFiles
import com.bedrock.addonsmanager.data.source.ModRepository
import com.bedrock.addonsmanager.data.source.ShellProvider
import com.google.gson.reflect.TypeToken
import com.bedrock.addonsmanager.data.model.PackManifest
import com.bedrock.addonsmanager.data.model.WorldPackEntry
import com.bedrock.addonsmanager.data.model.SortOrder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModParsingTest {

    @Test
    fun testParseStandardManifest() {
        val sampleJson = """
        {
          "format_version": 2,
          "header": {
            "name": "Illager Invasion Resources",
            "description": "Bedrock port of Illager Invasion (Java mod by Dricky, maintained by Fuzss). MIT.",
            "uuid": "4a685714-98c2-4cab-943b-d6abcf810b9b",
            "version": [
              0,
              1,
              1
            ],
            "min_engine_version": [
              1,
              26,
              50
            ]
          },
          "modules": [
            {
              "type": "resources",
              "uuid": "a54d3920-b469-43c2-8fda-ffa804571405",
              "version": [
                0,
                1,
                1
              ]
            }
          ],
          "metadata": {
            "authors": [
              "Dricky",
              "Fuzss",
              "TylerMartinDev (Bedrock port)"
            ],
            "license": "MIT"
          }
        }
        """.trimIndent()

        val manifest = PackManifest.gson.fromJson(sampleJson, PackManifest::class.java)
        assertNotNull(manifest.header)
        assertEquals("Illager Invasion Resources", manifest.header?.name)
        assertEquals("4a685714-98c2-4cab-943b-d6abcf810b9b", manifest.header?.uuid)
        assertEquals(listOf(0, 1, 1), manifest.header?.version)
        assertEquals(listOf(1, 26, 50), manifest.header?.minEngineVersion)
        assertEquals(1, manifest.modulesSafe.size)
        assertEquals("resources", manifest.modulesSafe[0].type)
        assertEquals(3, manifest.metadata?.authors?.size)
    }

    @Test
    fun testParseWorldResourcePacksJson() {
        val sampleJson = """
        [
            {
                "pack_id" : "dab485e4-d011-45e5-a700-fd1ba4028c5b",
                "version" : [ 0, 0, 1 ]
            },
            {
                "pack_id" : "0415c61f-a8da-4b7f-9361-ffda1908861e",
                "subpack" : "default",
                "version" : [ 2, 11, 122 ]
            }
        ]
        """.trimIndent()

        val typeToken = object : TypeToken<List<WorldPackEntry>>() {}.type
        val list: List<WorldPackEntry> = PackManifest.gson.fromJson(sampleJson, typeToken)

        assertEquals(2, list.size)
        assertEquals("dab485e4-d011-45e5-a700-fd1ba4028c5b", list[0].packId)
        assertEquals(listOf(0, 0, 1), list[0].version)
        assertNull(list[0].subpack)

        assertEquals("0415c61f-a8da-4b7f-9361-ffda1908861e", list[1].packId)
        assertEquals("default", list[1].subpack)
        assertEquals(listOf(2, 11, 122), list[1].version)
    }

    @Test
    fun testAddAndRemoveActivePacks() {
        val initialEntries = mutableListOf(
            WorldPackEntry(packId = "uuid-1", version = listOf(1, 0, 0)),
            WorldPackEntry(packId = "uuid-2", version = listOf(1, 2, 3))
        )

        // Deactivate uuid-1
        initialEntries.removeAll { it.packId == "uuid-1" }
        assertEquals(1, initialEntries.size)
        assertEquals("uuid-2", initialEntries[0].packId)

        // Activate new mod uuid-3
        val newMod = WorldPackEntry(packId = "uuid-3", version = listOf(0, 1, 0))
        if (initialEntries.none { it.packId == newMod.packId }) {
            initialEntries.add(newMod)
        }

        assertEquals(2, initialEntries.size)
        val jsonOutput = PackManifest.gson.toJson(initialEntries)
        assertTrue(jsonOutput.contains("uuid-2"))
        assertTrue(jsonOutput.contains("uuid-3"))
        assertFalse(jsonOutput.contains("uuid-1"))
    }

    @Test
    fun testParseLangFile() {
        val langContent = """
            # Comment line
            pack.name=Illager Invasion Resources
            pack.description=Bedrock port of Illager Invasion
            // Another comment
            author=Fuzss
            name=Default Pack
        """.trimIndent()

        val langMap = ShellProvider.parseLangFile(langContent)
        assertEquals("Illager Invasion Resources", langMap["pack.name"])
        assertEquals("Bedrock port of Illager Invasion", langMap["pack.description"])
        assertEquals("Fuzss", langMap["author"])
        assertEquals("Default Pack", langMap["name"])
        assertEquals(4, langMap.size)
    }

    @Test
    fun testParseLangFileEmpty() {
        val langContent = ""
        val langMap = ShellProvider.parseLangFile(langContent)
        assertTrue(langMap.isEmpty())
    }

    @Test
    fun testParseLangFileWithLines() {
        val langContent = "name=Pack Name\nauthor=Some Author\n"
        val langMap = ShellProvider.parseLangFile(langContent)
        assertEquals("Pack Name", langMap["name"])
        assertEquals("Some Author", langMap["author"])
        assertEquals(2, langMap.size)
    }

    @Test
    fun testParseLangFileWithCommentsAndWhitespace() {
        val langContent = """
        # This is a comment
        name=Pack Name

        // Another comment
        author=Some Author

        pack.name=Translated Name
        """.trimIndent()

        val langMap = ShellProvider.parseLangFile(langContent)
        assertEquals("Translated Name", langMap["pack.name"])
        assertEquals("Pack Name", langMap["name"])
        assertEquals("Some Author", langMap["author"])
        assertEquals(3, langMap.size)
    }

    @Test
    fun testParseLangFileEscapedValues() {
        val langContent = "name=Pack\"Name\'s" + System.lineSeparator() + "author=Author\"With\"Quotes"
        val langMap = ShellProvider.parseLangFile(langContent)
        assertEquals("Pack\"Name\'s", langMap["name"])
        assertEquals("Author\"With\"Quotes", langMap["author"])
    }

    @Test
    fun testParseLangFileMultipleEntries() {
        val langContent = """
        key1=value1
        key2=value2
        key3=value3
        # Comment
        key4=value4
        """

        val langMap = ShellProvider.parseLangFile(langContent)
        assertEquals("value1", langMap["key1"])
        assertEquals("value2", langMap["key2"])
        assertEquals("value3", langMap["key3"])
        assertEquals("value4", langMap["key4"])
        assertEquals(4, langMap.size)
    }

    @Test
    fun testResolveFromLangFilesDirectlyWithEnUs() {
        val tempDir = File.createTempFile("mod_test", "").apply { deleteOnExit() }
        tempDir.delete()
        tempDir.mkdirs()

        try {
            val textsDir = File(tempDir, "texts")
            textsDir.mkdirs()

            val langFile = File(textsDir, "en_US.lang")
            langFile.writeText("""
                # Bedrock Mod Translations
                pack.name=Translated Pack Name
                pack.description=Translated description
                // Comment
                other.key=Some Value
            """.trimIndent())

            val (name, desc) = ModRepository.resolveFromLangFiles(
                packFolderPath = tempDir.absolutePath,
                originalName = "pack.name",
                originalDescription = "pack.description"
            )

            assertEquals("Translated Pack Name", name)
            assertEquals("Translated description", desc)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testResolveFromLangFilesPreservesNonKeyName() {
        val tempDir = File.createTempFile("mod_test", "").apply { deleteOnExit() }
        tempDir.delete()
        tempDir.mkdirs()

        try {
            val textsDir = File(tempDir, "texts")
            textsDir.mkdirs()

            val langFile = File(textsDir, "en_US.lang")
            langFile.writeText("pack.name=Should Not Overwrite\npack.description=Desc\n")

            // When manifest has a plain mod name instead of a translation key
            val (name, desc) = ModRepository.resolveFromLangFiles(
                packFolderPath = tempDir.absolutePath,
                originalName = "Custom Dragon Pack",
                originalDescription = "A pack with dragons"
            )

            assertEquals("Custom Dragon Pack", name)
            assertEquals("A pack with dragons", desc)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun plainManifestValuesDoNotNeedTranslationFileLookup() {
        assertFalse(ModRepository.shouldResolveFromLangFiles("Dragon Pack", "Adds new creatures"))
        assertTrue(ModRepository.shouldResolveFromLangFiles("pack.name", "pack.description"))
        assertTrue(ModRepository.shouldResolveFromLangFiles("Dragon Pack", ""))
    }

    @Test
    fun testResolveFromLangFilesFallbackWhenNoEnUs() {
        val tempDir = File.createTempFile("mod_test", "").apply { deleteOnExit() }
        tempDir.delete()
        tempDir.mkdirs()

        try {
            val textsDir = File(tempDir, "texts")
            textsDir.mkdirs()

            // Only de_DE.lang available, no en_US.lang
            val langFile = File(textsDir, "de_DE.lang")
            langFile.writeText("pack.name=Deutscher Name\npack.description=Deutsche Beschreibung\n")

            val (name, desc) = ModRepository.resolveFromLangFiles(
                packFolderPath = tempDir.absolutePath,
                originalName = "pack.name",
                originalDescription = "pack.description"
            )

            assertEquals("Deutscher Name", name)
            assertEquals("Deutsche Beschreibung", desc)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testResolveFromLangFilesNoTextsDir() {
        val tempDir = File.createTempFile("mod_test", "").apply { deleteOnExit() }
        tempDir.delete()
        tempDir.mkdirs()

        try {
            val originalName = "Some Pack"
            val originalDesc = "Some Description"
            val (name, desc) = ModRepository.resolveFromLangFiles(
                packFolderPath = tempDir.absolutePath,
                originalName = originalName,
                originalDescription = originalDesc
            )

            assertEquals(originalName, name)
            assertEquals(originalDesc, desc)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testResolveFromLangFilesFromArchive() {
        val tempZip = File.createTempFile("addon_test", ".mcpack").apply { deleteOnExit() }

        try {
            ZipOutputStream(FileOutputStream(tempZip)).use { zos ->
                val entry = ZipEntry("texts/en_US.lang")
                zos.putNextEntry(entry)
                val langContent = """
                    # In-archive lang
                    pack.name=Archive Pack Name
                    pack.description=Archive Pack Description
                """.trimIndent()
                zos.write(langContent.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            val (name, desc) = ModRepository.resolveFromLangFiles(
                packFolderPath = tempZip.absolutePath,
                originalName = "pack.name",
                originalDescription = "pack.description"
            )

            assertEquals("Archive Pack Name", name)
            assertEquals("Archive Pack Description", desc)
        } finally {
            tempZip.delete()
        }
    }

    @Test
    fun testSortOrderValues() {
        assertEquals("Name (A-Z)", SortOrder.NAME_ASC.label)
        assertEquals("Name (Z-A)", SortOrder.NAME_DESC.label)
        assertEquals("Newest First", SortOrder.NEWEST_FIRST.label)
        assertEquals("Oldest First", SortOrder.OLDEST_FIRST.label)
    }

    @Test
    fun testSortOrderFromOrdinal() {
        assertEquals(SortOrder.NAME_ASC, SortOrder.fromOrdinal(0))
        assertEquals(SortOrder.NAME_DESC, SortOrder.fromOrdinal(1))
        assertEquals(SortOrder.NEWEST_FIRST, SortOrder.fromOrdinal(2))
        assertEquals(SortOrder.OLDEST_FIRST, SortOrder.fromOrdinal(3))
        assertEquals(SortOrder.NAME_ASC, SortOrder.fromOrdinal(99)) // Default case
    }

    @Test
    fun testSemVerSorting() {
        val versions = listOf(
            "1.21.20",
            "1.21.130",
            "1.20.80",
            "1.21.2",
            "1.21.124",
            "1.19",
            "1.21.132",
            "26.0",
            "26.50"
        )

        val sorted = versions.sortedWith(CurseForgeClient.SemVerComparator())

        // Should be in descending order (highest first)
        assertEquals("26.50", sorted[0])
        assertEquals("26.0", sorted[1])
        assertEquals("1.21.132", sorted[2])
        assertEquals("1.21.130", sorted[3])
        assertEquals("1.21.124", sorted[4])
        assertEquals("1.21.20", sorted[5])
        assertEquals("1.21.2", sorted[6])
        assertEquals("1.20.80", sorted[7])
        assertEquals("1.19", sorted[8])
    }

    @Test
    fun testSemVerSortingWithSuffixes() {
        val versions = listOf(
            "1.21.20-beta",
            "1.21.20",
            "1.21.19",
            "1.20.0-rc1"
        )

        val sorted = versions.sortedWith(CurseForgeClient.SemVerComparator())

        // Suffixes are ignored for numeric comparison, so 1.21.20-beta == 1.21.20 numerically
        // The comparator will sort them as equal (order preserved or by string comparison)
        // Both 1.21.20 and 1.21.20-beta sort to same numeric value, so they can be in either order
        // Just verify they're in the right general order
        assertEquals("1.21.19", sorted[2])
        assertEquals("1.20.0-rc1", sorted[3])
        // First two should be the 1.21.20 variants in some order
        val firstTwo = sorted.take(2).toSet()
        assertEquals(setOf("1.21.20", "1.21.20-beta"), firstTwo)
    }

    @Test
    fun testWithoutCommentsStripsJsoncComments() {
        val jsonc = """
            {
              // Line comment about "header"
              "format_version": 2, /* block comment */
              "header": {
                "name": "http://example.com // keep inside string",
                "uuid": "abc-123"
              }
            }
        """.trimIndent()
        val stripped = ContentFiles.withoutComments(jsonc)
        val manifest = PackManifest.gson.fromJson(stripped, PackManifest::class.java)
        assertEquals(2, manifest.formatVersion)
        assertEquals("http://example.com // keep inside string", manifest.header?.name)
        assertEquals("abc-123", manifest.header?.uuid)
    }

    @Test
    fun testStripMinecraftColorCodesAndDependencies() {
        val colored = "§a§lSuper §gBedrock §rPack"
        assertEquals("Super Bedrock Pack", ShellProvider.stripMinecraftColorCodes(colored))

        val manifestJson = """
            {
              "format_version": 2,
              "header": {
                "name": "BP Pack",
                "uuid": "bp-uuid",
                "version": [1, 0, 0]
              },
              "modules": null,
              "dependencies": [
                { "uuid": "rp-uuid-1", "version": [1, 0, 0] },
                { "module_name": "@minecraft/server", "version": "1.12.0" }
              ]
            }
        """.trimIndent()
        val manifest = PackManifest.gson.fromJson(manifestJson, PackManifest::class.java)
        assertTrue(manifest.modulesSafe.isEmpty())
        assertEquals(2, manifest.dependenciesSafe.size)
        assertEquals("rp-uuid-1", manifest.dependenciesSafe[0].uuid)
        assertEquals("@minecraft/server", manifest.dependenciesSafe[1].moduleName)
    }
}