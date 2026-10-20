package dev.phoneagent.ssh

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import dev.phoneagent.data.SshServer
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

object SshRunner {

    fun execute(server: SshServer, command: String, timeoutSeconds: Int): String {
        if (server.type == SshServer.TYPE_LOCAL) {
            return executeLocal(command, timeoutSeconds)
        }

        var session: Session? = null
        var channel: ChannelExec? = null
        val timeout = timeoutSeconds.coerceIn(1, 300)

        try {
            val jsch = JSch()
            if (server.authType == SshServer.AUTH_KEY) {
                val passphrase = server.passphrase.ifBlank { null }
                jsch.addIdentity(
                    "phone-agent-${server.id}",
                    server.privateKey.toByteArray(Charsets.UTF_8),
                    null,
                    passphrase?.toByteArray(Charsets.UTF_8)
                )
            }

            session = jsch.getSession(server.username, server.host, server.port)
            if (server.authType == SshServer.AUTH_PASSWORD) {
                session.setPassword(server.password)
            }
            session.setConfig("StrictHostKeyChecking", "no")
            session.setConfig(
                "PreferredAuthentications",
                "publickey,password,keyboard-interactive"
            )
            session.setServerAliveInterval(15_000)
            session.connect(15_000)

            channel = session.openChannel("exec") as ChannelExec
            channel.setCommand(command)
            val stdout = ByteArrayOutputStream()
            val stderr = ByteArrayOutputStream()
            channel.setOutputStream(stdout)
            channel.setErrStream(stderr)
            channel.connect(10_000)

            val deadline = System.currentTimeMillis() + timeout * 1000L
            var timedOut = false
            while (!channel.isClosed) {
                if (System.currentTimeMillis() > deadline) {
                    timedOut = true
                    break
                }
                Thread.sleep(100)
            }

            val exitCode = if (channel.isClosed) channel.exitStatus else -1
            if (timedOut) {
                runCatching { channel.disconnect() }
            }

            val outText = stdout.toString(Charsets.UTF_8.name())
            val errText = stderr.toString(Charsets.UTF_8.name())

            val builder = StringBuilder()
            if (outText.isNotBlank()) builder.append(outText.trimEnd())
            if (errText.isNotBlank()) {
                if (builder.isNotEmpty()) builder.append('\n')
                builder.append("[stderr]\n").append(errText.trimEnd())
            }
            if (timedOut) {
                builder.append("\n[таймаут ${timeout}с, команда прервана]")
            } else if (exitCode != 0) {
                builder.append("\n[exit code $exitCode]")
            }

            return builder.toString()
                .ifBlank { "(пустой вывод, exit code $exitCode)" }
                .take(20_000)
        } finally {
            runCatching { channel?.disconnect() }
            runCatching { session?.disconnect() }
        }
    }

    fun sftpUpload(server: SshServer, localFile: File, remotePath: String) {
        require(server.type != SshServer.TYPE_LOCAL) { "SFTP недоступен для локального профиля" }
        var session: Session? = null
        var channel: ChannelSftp? = null
        try {
            session = openSession(server)
            channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(10_000)
            channel.put(localFile.absolutePath, remotePath)
        } finally {
            runCatching { channel?.disconnect() }
            runCatching { session?.disconnect() }
        }
    }

    fun sftpDownload(server: SshServer, remotePath: String, localFile: File) {
        require(server.type != SshServer.TYPE_LOCAL) { "SFTP недоступен для локального профиля" }
        localFile.parentFile?.mkdirs()
        var session: Session? = null
        var channel: ChannelSftp? = null
        try {
            session = openSession(server)
            channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(10_000)
            channel.get(remotePath, localFile.absolutePath)
        } finally {
            runCatching { channel?.disconnect() }
            runCatching { session?.disconnect() }
        }
    }

    private fun openSession(server: SshServer): Session {
        val jsch = JSch()
        if (server.authType == SshServer.AUTH_KEY) {
            val passphrase = server.passphrase.ifBlank { null }
            jsch.addIdentity(
                "phone-agent-${server.id}",
                server.privateKey.toByteArray(Charsets.UTF_8),
                null,
                passphrase?.toByteArray(Charsets.UTF_8)
            )
        }
        val session = jsch.getSession(server.username, server.host, server.port)
        if (server.authType == SshServer.AUTH_PASSWORD) {
            session.setPassword(server.password)
        }
        session.setConfig("StrictHostKeyChecking", "no")
        session.setConfig(
            "PreferredAuthentications",
            "publickey,password,keyboard-interactive"
        )
        session.setServerAliveInterval(15_000)
        session.connect(15_000)
        return session
    }

    fun executeLocal(command: String, timeoutSeconds: Int): String {
        val timeout = timeoutSeconds.coerceIn(1, 300)
        val process = ProcessBuilder("sh", "-c", command)
            .redirectErrorStream(true)
            .start()

        val output = StringBuilder()
        val reader = Thread {
            runCatching {
                process.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (output.length < 40_000) output.appendLine(line)
                    }
                }
            }
        }

        try {
            reader.start()
            val finished = process.waitFor(timeout.toLong(), TimeUnit.SECONDS)
            if (!finished) {
                runCatching { reader.join(1000) }
                val partial = output.toString().trimEnd()
                return buildString {
                    if (partial.isNotBlank()) append(partial).append('\n')
                    append("[таймаут ${timeout}с, процесс остановлен]")
                }.take(20_000)
            }

            runCatching { reader.join(2000) }
            val exitCode = runCatching { process.exitValue() }.getOrDefault(-1)
            val text = output.toString().trimEnd()
            return buildString {
                append(text.ifBlank { "(пустой вывод)" })
                if (exitCode != 0) append("\n[exit code $exitCode]")
            }.take(20_000)
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
