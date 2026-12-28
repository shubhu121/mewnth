package app.mewnth.android

import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import app.mewnth.platform.PermissionRequester
import kotlinx.coroutines.CompletableDeferred

/** Lets shared code ask for a permission without knowing about activities. */
class ActivityPermissions : PermissionRequester {
    private var activity: ComponentActivity? = null
    private var launcher: ActivityResultLauncher<String>? = null
    private var answer: CompletableDeferred<Boolean>? = null

    fun attach(activity: ComponentActivity) {
        this.activity = activity
        launcher = activity.registerForActivityResult(RequestPermission()) { answer?.complete(it) }
    }

    fun detach(activity: ComponentActivity) {
        if (this.activity !== activity) return
        this.activity = null
        launcher = null
        answer?.complete(false)
    }

    override suspend fun request(permission: String): Boolean {
        val host = activity ?: return false
        if (host.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return true
        val pending = CompletableDeferred<Boolean>().also { answer = it }
        launcher?.launch(permission) ?: return false
        return pending.await()
    }
}
