package com.nexoracloud.app

import android.app.Application
import com.nexoracloud.app.data.store.ActivityLog
import com.nexoracloud.app.data.vault.VaultRepository
import com.nexoracloud.app.data.store.TrashStore
import com.nexoracloud.app.data.tdlib.TdRepository
import com.nexoracloud.app.transfer.TransferManager

/** Penyimpan singleton aplikasi (TDLib + antrean transfer). */
object Graph {
    lateinit var td: TdRepository
        private set
    lateinit var transfers: TransferManager
        private set
    lateinit var log: ActivityLog
        private set
    lateinit var trash: TrashStore
        private set
    lateinit var vault: VaultRepository
        private set

    fun init(app: Application) {
        if (::td.isInitialized) return
        log = ActivityLog(app)
        trash = TrashStore(app)
        vault = VaultRepository(app)
        td = TdRepository(app)
        transfers = TransferManager(app, td, log)
    }
}

class NexoraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }
}
