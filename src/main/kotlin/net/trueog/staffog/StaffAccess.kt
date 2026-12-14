package net.trueog.staffog

import org.bukkit.configuration.file.YamlConfiguration
import proto.StaffList
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.*

// Staff-Auth's users may join only from the IP they signed in from, until that sign-in expires
object StaffAccess {
    private class SignIn(val ip: String, val until: Long)

    // Only who is staff is kept on disk, so after a restart staff stay out until Staff-Auth sends the list again
    @Volatile
    private var staff: Map<UUID, SignIn>? = null
    private var saved: Set<UUID>? = null
    private lateinit var file: File

    fun load(file: File) {
        this.file = file
        if (!file.exists()) return
        staff = YamlConfiguration.loadConfiguration(file).getStringList("staff")
            .mapNotNull { runCatching { UUID.fromString(it) }.getOrNull() }.associateWith { SignIn("", 0) }
        saved = staff?.keys
    }

    @Synchronized
    fun replace(list: StaffList) {
        val now = System.currentTimeMillis()
        val next = list.membersList.associate { UUID.fromString(it.uuid) to SignIn(it.ip, now + it.secondsLeft * 1000) }
        staff = next
        if (next.keys == saved) return
        val yaml = YamlConfiguration()
        yaml.set("staff", next.keys.map { it.toString() })
        val temporary = File(file.parentFile, "${file.name}.tmp")
        temporary.writeText(yaml.saveToString())
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        saved = next.keys
    }

    fun mayJoin(uuid: UUID, ip: String): Boolean {
        val signIn = (staff ?: return true)[uuid] ?: return true
        return signIn.ip.isNotEmpty() && signIn.ip == ip && System.currentTimeMillis() < signIn.until
    }
}
