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
    fun canFreeze(role: SpaceRole, ownPackage: String, target: String, system: Boolean, launchable: Boolean) =
        role == SpaceRole.OWNED_WORK && target != ownPackage && !system && launchable && validPackage(target)
    fun canAddBuiltIn(role: SpaceRole, ownPackage: String, target: String, builtIn: Boolean, inWork: Boolean) =
        role == SpaceRole.OWNED_WORK && target != ownPackage && builtIn && !inWork && validPackage(target)
    const val MAX_PARTS = 128
    /** Every part must be a readable file, and together they must fit the size limit. */
    fun canTransfer(sizes: List<Long>) = sizes.size in 1..MAX_PARTS && sizes.all { it in 1..BoundedApkCopy.MAX_BYTES } && sizes.sum() <= BoundedApkCopy.MAX_BYTES
    fun copyState(inWork: Boolean, readable: Boolean): CopyState = when {
        inWork -> CopyState.IN_WORK
        readable -> CopyState.READY
        else -> CopyState.UNAVAILABLE
    }
    /** Only a file from Spaces' own provider in another profile, which Android marks with a user number. */
    fun canReceiveCopy(role: SpaceRole, scheme: String?, authority: String?, ownPackage: String) =
        canReviewApk(role, scheme) && authority != null && Regex("[0-9]{1,9}@" + Regex.escape("$ownPackage.reviewed")).matches(authority)
    fun canReviewApk(role: SpaceRole, scheme: String?) =
        role == SpaceRole.OWNED_WORK && scheme == "content"
    fun canImportApk(role: SpaceRole, allowed: Boolean, scheme: String?) =
        allowed && canReviewApk(role, scheme)
    fun canExport(role: SpaceRole, own: String, target: String, system: Boolean, split: Boolean) =
        role == SpaceRole.PERSONAL && target != own && !system && !split && validPackage(target)
    /** Unlike saving to one file, copying takes every part of an app along. */
    fun canCopy(role: SpaceRole, own: String, target: String, system: Boolean) =
        role == SpaceRole.PERSONAL && target != own && !system && validPackage(target)
    fun validPackage(value: String) = value.length in 3..255 && Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+").matches(value)
}
