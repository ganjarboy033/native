package com.nexoracloud.app

import android.app.Application
import com.nexoracloud.app.data.tdlib.TdRepository
import com.nexoracloud.app.transfer.TransferManager

/** Penyimpan singleton aplikasi (TDLib + antrean transfer). */
object Graph {
    lateinit var td: TdRepository
        private set
    lateinit var transfers: TransferManager
        private set

    fun init(app: Application) {
        if (::td.isInitialized) return
        td = TdRepository(app)
        transfers = TransferManager(app, td)
    }
}

class NexoraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }
}
