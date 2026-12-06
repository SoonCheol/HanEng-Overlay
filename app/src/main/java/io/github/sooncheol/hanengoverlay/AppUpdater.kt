package io.github.sooncheol.hanengoverlay

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Button
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Updates originate only from this repository's GitHub Releases, never key input. */
internal class AppUpdater(private val activity: Activity, private val button: Button) {
    private val executor = Executors.newSingleThreadExecutor()
    private var busy = false
    @Volatile private var closed = false
    private val releaseRoot = "https://github.com/SoonCheol/HanEng-Overlay/releases"
    private data class Release(val code: Long, val name: String, val tag: String, val sha: String, val size: Long)

    fun check(manual: Boolean) {
        if (busy || closed) return
        busy = true
        button.isEnabled = false
        button.text = "업데이트 확인 중..."
        executor.execute {
            try {
                val release = connection("$releaseRoot/latest/download/update.json") { conn ->
                    if (conn.responseCode == 404) null
                    else {
                        require(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
                        val bytes = conn.inputStream.use { input ->
                            val result = java.io.ByteArrayOutputStream()
                            val buf = ByteArray(1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                require(result.size() + n <= 16384) { "metadata too large" }
                                result.write(buf, 0, n)
                            }
                            result.toByteArray()
                        }
                        val json = JSONObject(String(bytes, Charsets.UTF_8))
                        Release(json.getLong("versionCode"), json.getString("versionName"), json.getString("tag"),
                            json.getString("sha256").lowercase(), json.getLong("size")).also {
                            require(it.code > 0 && it.tag == "build-${it.code}" &&
                                it.sha.matches(Regex("[0-9a-f]{64}")) && it.size in 1..50_000_000L &&
                                it.name.length in 1..80)
                        }
                    }
                }
                ui {
                    reset()
                    if (release != null && release.code > BuildConfig.VERSION_CODE.toLong()) offer(release)
                    else if (manual) toast(if (release == null) "배포된 업데이트가 없습니다." else "최신 버전입니다.")
                }
            } catch (_: Exception) {
                ui { reset(); if (manual) toast("업데이트 확인 실패. 인터넷 연결을 확인하세요.") }
            }
        }
    }

    private fun offer(release: Release) {
        AlertDialog.Builder(activity).setTitle("새 버전 ${release.name}")
            .setMessage("현재 v${BuildConfig.VERSION_NAME}\n새 APK를 다운로드하여 업데이트하시겠습니까?")
            .setNegativeButton("나중에", null)
            .setPositiveButton("업데이트") { _, _ -> download(release) }.show()
    }

    private fun download(release: Release) {
        if (busy || closed) return
        if (!activity.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(activity).setTitle("업데이트 설치 권한")
                .setMessage("이 앱의 출처를 알 수 없는 앱 설치를 허용한 후 업데이트 확인을 다시 눌러 주세요.")
                .setNegativeButton("취소", null)
                .setPositiveButton("설정") { _, _ ->
                    try { activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))) }
                    catch (_: Exception) { toast("설정 화면을 열 수 없습니다.") }
                }.show()
            return
        }
        busy = true
        button.isEnabled = false
        button.text = "업데이트 다운로드 중..."
        executor.execute {
            val dir = File(activity.cacheDir, "updates")
            val token = java.util.UUID.randomUUID().toString()
            val part = File(dir, "$token.part")
            val apk = File(dir, "$token.apk")
            try {
                require(dir.isDirectory || dir.mkdirs())
                part.delete()
                apk.delete()
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                connection("$releaseRoot/download/${release.tag}/HanEng-Overlay.apk") { conn ->
                    require(conn.responseCode == 200)
                    conn.inputStream.use { input ->
                        part.outputStream().use { output ->
                            val buf = ByteArray(32768)
                            while (true) {
                                kotlin.check(!closed)
                                val n = input.read(buf)
                                if (n < 0) break
                                total += n
                                require(total <= release.size)
                                digest.update(buf, 0, n)
                                output.write(buf, 0, n)
                            }
                        }
                    }
                }
                require(total == release.size && digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == release.sha)
                kotlin.check(!closed)
                require(part.renameTo(apk))
                verifyApk(apk, release)
                if (closed) { apk.delete(); return@execute }
                ui {
                    reset()
                    try {
                        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.updates", apk)
                        activity.startActivity(Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        })
                    } catch (_: Exception) { toast("APK 설치 화면을 열 수 없습니다.") }
                }
            } catch (_: Exception) {
                part.delete()
                apk.delete()
                ui { reset(); toast("업데이트 실패: 다운로드 또는 APK 서명을 확인할 수 없습니다.") }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyApk(apk: File, release: Release) {
        val pm = activity.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = requireNotNull(pm.getPackageArchiveInfo(apk.absolutePath, flags))
        val installed = pm.getPackageInfo(activity.packageName, flags)
        fun signers(info: PackageInfo) = if (Build.VERSION.SDK_INT >= 28)
            info.signingInfo?.apkContentsSigners?.toSet().orEmpty() else info.signatures?.toSet().orEmpty()
        val code = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        val expected = signers(installed)
        require(archive.packageName == activity.packageName && code == release.code &&
            code > BuildConfig.VERSION_CODE && expected.isNotEmpty() && signers(archive) == expected)
    }

    private fun <T> connection(url: String, block: (HttpURLConnection) -> T): T {
        var next = URL(url)
        repeat(6) {
            require(next.protocol == "https" && (next.host == "github.com" ||
                next.host.endsWith(".githubusercontent.com")))
            val conn = next.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 12000
            conn.readTimeout = 20000
            conn.setRequestProperty("User-Agent", "HanEng-Overlay")
            try {
                if (conn.responseCode in listOf(301, 302, 303, 307, 308)) {
                    next = URL(next, requireNotNull(conn.getHeaderField("Location")))
                } else return block(conn)
            } finally { conn.disconnect() }
        }
        error("too many redirects")
    }

    private fun reset() {
        busy = false
        button.isEnabled = true
        button.text = "업데이트 확인 · v${BuildConfig.VERSION_NAME}"
    }
    private fun toast(message: String) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
    private fun ui(block: () -> Unit) {
        activity.runOnUiThread { if (!closed && !activity.isFinishing && !activity.isDestroyed) block() }
    }
    fun close() { closed = true; executor.shutdownNow() }
}
