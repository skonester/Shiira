package com.skonester.shiira.browser.data

/**
 * Pure JVM state machine for the Recovery Key & Saved Passwords vault (Parts D & E).
 *
 * Invariant enforced across **every** state:
 * - [VaultSnapshot.localVaultAvailable] is **always `true`**. Skipping or losing the recovery key
 *   never locks out saving or filling logins on this phone.
 */
enum class VaultState {
    /** Default: no recovery key created. Local logins work normally; sync is off. */
    NOT_SET_UP,

    /** 24-word key generated; waiting for user confirmation before wrapping & enabling sync. */
    KEY_CREATED,

    /** Key exists and this device holds an unlocked/wrapped copy; sync is ON. */
    UNLOCKED,

    /** Key exists in the account, but this device has no wrapped copy yet; sync paused until unlocked. */
    LOCKED,

    /** Vault reset completed; synced copies cleared and device returned to local-only state. */
    RESET
}

enum class VaultBadge {
    OFF,
    ON,
    LOCKED
}

data class VaultSnapshot(
    val state: VaultState = VaultState.NOT_SET_UP,
    val hasDeviceWrappedKey: Boolean = false,
    val deviceBiometricUnlockEnabled: Boolean = true,
    val verifier: RecoveryKeyCrypto.RecoveryKeyVerifier? = null,
    val keepDeviceOnly: Boolean = false
) {
    /** Local saved logins & passkeys always work regardless of recovery key state (Part E1). */
    val localVaultAvailable: Boolean
        get() = true

    val syncEnabled: Boolean
        get() = state == VaultState.UNLOCKED && !keepDeviceOnly

    val badge: VaultBadge
        get() = when (state) {
            VaultState.UNLOCKED -> if (keepDeviceOnly) VaultBadge.OFF else VaultBadge.ON
            VaultState.LOCKED -> VaultBadge.LOCKED
            VaultState.NOT_SET_UP, VaultState.KEY_CREATED, VaultState.RESET -> VaultBadge.OFF
        }

    val statusRowSubtitle: String
        get() = when (badge) {
            VaultBadge.ON -> "Sync on · Only your devices can read it"
            VaultBadge.LOCKED -> "Sync paused · Enter your recovery key"
            VaultBadge.OFF -> "Sync off · Set up a recovery key"
        }
}

sealed interface VaultEvent {
    data object BeginCreateKey : VaultEvent
    data class ConfirmKeyCreated(
        val verifier: RecoveryKeyCrypto.RecoveryKeyVerifier,
        val wrapOnThisDevice: Boolean
    ) : VaultEvent
    data object CancelSetup : VaultEvent
    data object DeviceMissingWrappedKey : VaultEvent
    data class UnlockWithKey(val keyVerified: Boolean, val wrapOnThisDevice: Boolean) : VaultEvent
    data object KeepDeviceOnly : VaultEvent
    data object ResetVault : VaultEvent
}

object VaultStateMachine {
    fun reduce(current: VaultSnapshot, event: VaultEvent): VaultSnapshot {
        return when (event) {
            VaultEvent.BeginCreateKey -> current.copy(
                state = VaultState.KEY_CREATED,
                keepDeviceOnly = false
            )

            is VaultEvent.ConfirmKeyCreated -> current.copy(
                state = if (event.wrapOnThisDevice) VaultState.UNLOCKED else VaultState.LOCKED,
                hasDeviceWrappedKey = event.wrapOnThisDevice,
                deviceBiometricUnlockEnabled = event.wrapOnThisDevice,
                verifier = event.verifier,
                keepDeviceOnly = false
            )

            VaultEvent.CancelSetup -> when (current.state) {
                VaultState.KEY_CREATED -> current.copy(
                    state = if (current.verifier != null) VaultState.LOCKED else VaultState.NOT_SET_UP
                )
                else -> current
            }

            VaultEvent.DeviceMissingWrappedKey -> if (current.verifier != null || current.state == VaultState.UNLOCKED) {
                current.copy(
                    state = VaultState.LOCKED,
                    hasDeviceWrappedKey = false
                )
            } else {
                current
            }

            is VaultEvent.UnlockWithKey -> if (event.keyVerified) {
                current.copy(
                    state = VaultState.UNLOCKED,
                    hasDeviceWrappedKey = event.wrapOnThisDevice,
                    deviceBiometricUnlockEnabled = event.wrapOnThisDevice,
                    keepDeviceOnly = false
                )
            } else {
                current
            }

            VaultEvent.KeepDeviceOnly -> current.copy(
                state = VaultState.NOT_SET_UP,
                hasDeviceWrappedKey = false,
                keepDeviceOnly = true
            )

            VaultEvent.ResetVault -> VaultSnapshot(
                state = VaultState.RESET,
                hasDeviceWrappedKey = false,
                deviceBiometricUnlockEnabled = true,
                verifier = null,
                keepDeviceOnly = false
            )
        }
    }
}
