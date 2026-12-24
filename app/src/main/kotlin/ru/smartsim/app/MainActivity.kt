package ru.smartsim.app

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import ru.smartsim.app.sys.Alarms
import ru.smartsim.app.sys.Core
import ru.smartsim.app.ui.Root

lateinit var core: Core
    internal set

open class SimApp : Application() {
    override fun onCreate() {
        super.onCreate()
        core = Core(this)
        Alarms.channels(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { core.resume(); core.sound.musicOn(true) }
            override fun onStop(owner: LifecycleOwner) { core.pause(); core.sound.musicOn(false) }
        })
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        take(intent)
        setContent { Root() }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent) }
    private fun take(i: Intent?) { val a = i?.getStringExtra("open") ?: return; jump.value = a to i.getIntExtra("arg", -1); i.removeExtra("open") }

    companion object { /** Куда перейти после нажатия на уведомление. */ val jump = MutableStateFlow<Pair<String, Int>?>(null) }
}
