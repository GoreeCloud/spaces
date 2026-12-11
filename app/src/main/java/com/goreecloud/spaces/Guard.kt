package com.goreecloud.spaces

internal enum class SpaceRole { PERSONAL, OWNED_WORK, OTHER_WORK }
internal object Guard {
    fun role(managed: Boolean, owner: Boolean): SpaceRole = when {
        managed && owner -> SpaceRole.OWNED_WORK
        managed -> SpaceRole.OTHER_WORK
        else -> SpaceRole.PERSONAL
    }
    fun canProvision(role: SpaceRole, platformAllowed: Boolean, otherProfiles: Boolean) =
        role == SpaceRole.PERSONAL && platformAllowed && !otherProfiles
    fun canSuspend(role: SpaceRole, ownPackage: String, target: String, system: Boolean, launchable: Boolean) =
        role == SpaceRole.OWNED_WORK && target != ownPackage && !system && launchable && validPackage(target)
    fun canInstallExisting(role: SpaceRole, affiliated: Boolean, ownPackage: String, target: String) =
        role == SpaceRole.OWNED_WORK && affiliated && target != ownPackage && validPackage(target)
    fun canReviewApk(role: SpaceRole, scheme: String?) =
        role == SpaceRole.OWNED_WORK && scheme == "content"
    fun canImportApk(role: SpaceRole, allowed: Boolean, scheme: String?) =
        allowed && canReviewApk(role, scheme)
    fun canExport(role: SpaceRole, own: String, target: String, system: Boolean, split: Boolean) =
        role == SpaceRole.PERSONAL && target != own && !system && !split && validPackage(target)
    fun validPackage(value: String) = value.length in 3..255 && Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+").matches(value)
}
