package com.wedledger.app

import com.wedledger.core.backup.BackupDesk
import com.wedledger.core.data.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.notifications.Reminders
import com.wedledger.core.scan.ScanDesk
import com.wedledger.core.scan.TextReader
import com.wedledger.core.security.DatabaseKey
import com.wedledger.core.security.SecureFiles
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Lets tests on a phone look behind the screens. Only the "verify" build has it; debug and release know nothing of it.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface TestDoor {
    fun hub(): Hub

    fun ledger(): Ledger

    fun pantry(): Pantry

    fun registry(): Registry

    fun setup(): Setup

    fun documents(): DocumentStore

    fun lock(): AppLock

    fun backups(): BackupDesk

    fun scans(): ScanDesk

    fun reader(): TextReader

    fun database(): WedLedgerDatabase

    fun key(): DatabaseKey

    fun files(): SecureFiles

    fun reminders(): Reminders

    fun preferences(): PreferenceStore
}
