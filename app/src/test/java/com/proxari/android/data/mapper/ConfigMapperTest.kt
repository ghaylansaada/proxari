package com.proxari.android.data.mapper

import com.proxari.android.data.local.entity.ConfigEntity
import com.proxari.android.domain.model.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfigMapperTest {

    @Test
    fun `default entity maps to default domain config`() {
        val domain = ConfigEntity.DEFAULT.toDomain()
        assertEquals(AppConfig.DEFAULT, domain)
    }

    @Test
    fun `round trip preserves values`() {
        val original = AppConfig(
            vpsSshHost = "example.test",
            vpsSshPort = 2222,
            rotationAfterSessions = 7,
            healthCheckUrl = "https://example.test/health",
        )
        val roundTripped = original.toEntity().toDomain()
        assertEquals(original, roundTripped)
    }
}
