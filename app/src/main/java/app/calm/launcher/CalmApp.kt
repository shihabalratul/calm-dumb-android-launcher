package app.calm.launcher

import android.app.Application

class CalmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }
}
