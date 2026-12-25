package com.officestock.app

import android.app.Application
import com.officestock.app.data.repository.InventoryRepository

class OfficeStockApp : Application() {
    lateinit var repository: InventoryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = InventoryRepository(this)
    }
}
