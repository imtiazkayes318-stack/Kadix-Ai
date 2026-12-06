package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.catalog.KadixCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `verify KADIX AI branding and Firebase config resources`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val tagline = context.getString(R.string.tagline)
        val dbId = context.getString(R.string.firestore_database_id)
        val storeUrl = context.getString(R.string.store_url)

        assertEquals("KADIX AI", appName)
        assertEquals("Your Intelligence. Your Workspace.", tagline)
        assertTrue(dbId.isNotBlank())
        assertEquals(KadixCatalog.OFFICIAL_STORE_URL, storeUrl)
    }
}
