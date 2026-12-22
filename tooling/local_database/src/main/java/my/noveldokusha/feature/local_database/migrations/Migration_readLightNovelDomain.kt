@file:Suppress("FunctionName")

package my.noveldokusha.feature.local_database.migrations

import androidx.sqlite.db.SupportSQLiteDatabase

@Suppress("UnusedReceiverParameter")
internal fun MigrationsList.readLightNovelDomainChange_1_today(
    it: SupportSQLiteDatabase
) {
    // readlightnovel source changed its domain to "today"
    val old1 = "www.readlightnovel.org"
    val old2 = "www.readlightnovel.me"
    val new = "www.readlightnovel.today"
    this.rewriteDomain(it, mapOf(old1 to new, old2 to new))
}

internal fun MigrationsList.readLightNovelDomainChange_2_meme(
    it: SupportSQLiteDatabase,
) = this.websiteDomainChangeHelper(
    it,
    oldDomain = "www.readlightnovel.today",
    newDomain = "www.readlightnovel.meme",
)
