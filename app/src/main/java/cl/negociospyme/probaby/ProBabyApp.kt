package cl.negociospyme.probaby

import android.app.Application
import cl.negociospyme.probaby.data.EventStore
import cl.negociospyme.probaby.data.Prefs
import cl.negociospyme.probaby.service.Alerts

class ProBabyApp : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var events: EventStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        events = EventStore(this)
        Alerts.createChannels(this)
    }

    companion object {
        lateinit var instance: ProBabyApp
            private set
    }
}
