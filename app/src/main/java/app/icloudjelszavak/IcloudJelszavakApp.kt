package app.icloudjelszavak

import android.app.Application
import app.icloudjelszavak.apple.AppleAuthConfig
import app.icloudjelszavak.apple.AppleIdTokenVerifier
import app.icloudjelszavak.apple.AppleJwksClient
import app.icloudjelszavak.apple.ApplePendingAuth
import app.icloudjelszavak.apple.IcloudPasswordSync
import app.icloudjelszavak.vault.KeystoreVaultKey
import app.icloudjelszavak.vault.VaultRepository

class IcloudJelszavakApp : Application() {
    val authConfig: AppleAuthConfig by lazy {
        AppleAuthConfig.fromBuildConfig(
            servicesId = BuildConfig.APPLE_SERVICES_ID,
            redirectUri = BuildConfig.APPLE_REDIRECT_URI,
        )
    }
    val repository: VaultRepository by lazy { VaultRepository(this, KeystoreVaultKey()) }
    val pendingAuth: ApplePendingAuth by lazy { ApplePendingAuth(this) }
    val jwks: AppleJwksClient = AppleJwksClient()
    val verifier: AppleIdTokenVerifier = AppleIdTokenVerifier()
    val sync: IcloudPasswordSync = IcloudPasswordSync()
}
