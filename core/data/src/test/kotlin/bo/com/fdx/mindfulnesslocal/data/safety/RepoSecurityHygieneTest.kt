package bo.com.fdx.mindfulnesslocal.data.safety

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class RepoSecurityHygieneTest {

    @Test
    fun trackedFilesContainNoSecretsLocalUserPathsOrDeviceSerials() {
        val rootDir = resolveProjectRootDir()
        val scanRoots = listOf(
            File(rootDir, "app/src"),
            File(rootDir, "core"),
            File(rootDir, "docs"),
            File(rootDir, "supabase"),
            File(rootDir, "AGENTS.md"),
            File(rootDir, "CLAUDE.md"),
            File(rootDir, "README.md"),
            File(rootDir, "ARCHITECTURE.md"),
            File(rootDir, "DECISIONS.md"),
            File(rootDir, "ROADMAP.md"),
        )

        val forbiddenPatterns = listOf(
            "Windows user profile path" to Regex("""C:\\Users\\(?!canary_user)[^\\\s]+""", RegexOption.IGNORE_CASE),
            "file URI to local Windows user profile" to Regex("""file:///c:/Users/""", RegexOption.IGNORE_CASE),
            "GitHub personal/OAuth token" to Regex("""\b(ghp|gho|ghu|ghs|github_pat)_[A-Za-z0-9_]{12,}\b"""),
            "Google API key" to Regex("""\bAIza[0-9A-Za-z\-_]{25,}\b"""),
            "Supabase secret/service_role key" to Regex("""(sb_secret_[A-Za-z0-9_\-]{12,}|SUPABASE_SERVICE_ROLE_KEY\s*[:=]\s*["']?[A-Za-z0-9._-]{12,})"""),
            "Private key header" to Regex("""-----BEGIN [A-Z ]*PRIVATE KEY-----"""),
            "Hardcoded JWT token" to Regex("""\beyJ[A-Za-z0-9_-]{15,}\.[A-Za-z0-9_-]{15,}\.[A-Za-z0-9_-]{10,}\b"""),
            "Known personal device serial" to Regex("""\b(R58TB14KR1K|142925557B107734)\b"""),
        )

        val violations = mutableListOf<String>()

        scanRoots.filter { it.exists() }.forEach { entry ->
            val files = if (entry.isDirectory) {
                entry.walkTopDown().filter { file ->
                    file.isFile &&
                        !file.absolutePath.contains("${File.separator}build${File.separator}") &&
                        file.extension.lowercase() in setOf("kt", "java", "xml", "md", "sql", "kts", "properties", "yml", "yaml", "json")
                }.toList()
            } else {
                listOf(entry)
            }

            files.forEach { file ->
                val relativePath = file.relativeTo(rootDir).path.replace('\\', '/')
                if (relativePath == "core/data/src/test/kotlin/bo/com/fdx/mindfulnesslocal/data/safety/RepoSecurityHygieneTest.kt") {
                    return@forEach
                }
                val content = file.readText()
                forbiddenPatterns.forEach { (label, regex) ->
                    val match = regex.find(content)
                    if (match != null) {
                        violations.add("$relativePath contains forbidden $label")
                    }
                }
            }
        }

        assertTrue(
            violations.isEmpty(),
            "Security hygiene check failed:\n${violations.joinToString("\n")}",
        )
    }

    @Test
    fun gitignoreProtectsSensitiveCredentialsAndLocalState() {
        val rootDir = resolveProjectRootDir()
        val gitignore = File(rootDir, ".gitignore")
        assertTrue(gitignore.exists(), ".gitignore must exist.")
        val lines = gitignore.readLines().map { it.trim() }.toSet()

        val requiredIgnores = listOf(
            "local.properties",
            "secrets.properties",
            "keystore.properties",
            ".env*",
            "*.jks",
            "*.keystore",
            "*.pem",
            "*.key",
            "google-services.json",
            "private/",
            ".local/",
        )

        requiredIgnores.forEach { pattern ->
            assertTrue(pattern in lines, ".gitignore must ignore '$pattern' to protect credentials.")
        }
    }

    private fun resolveProjectRootDir(): File {
        var current: File? = File(".").canonicalFile
        while (current != null) {
            if (File(current, "settings.gradle.kts").exists()) {
                return current
            }
            current = current.parentFile
        }
        return File(".").canonicalFile
    }
}
