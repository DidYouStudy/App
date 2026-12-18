// Co-authored-by: Gemini 4 Neon
package com.android.sample.model.profile

import com.android.sample.model.groupsession.DemoGroupSessionCatalog

/**
 * Decorator around a real [ProfileRepository] that resolves synthetic demo host and participant
 * UIDs locally while delegating all real user profile operations to [delegate].
 */
class DemoProfileRepository(private val delegate: ProfileRepository) : ProfileRepository {
  override suspend fun getProfile(userId: String): Result<UserProfile?> {
    val demoName = DemoGroupSessionCatalog.demoUsernames[userId]
    if (demoName != null) {
      return Result.success(UserProfile(uid = userId, username = demoName))
    }
    return delegate.getProfile(userId)
  }

  override suspend fun createProfile(userId: String): Result<UserProfile> =
      delegate.createProfile(userId)

  override suspend fun updateUsername(userId: String, username: String): Result<UserProfile> =
      delegate.updateUsername(userId, username)

  override suspend fun updateProfilePictureUrl(userId: String, url: String?): Result<Unit> =
      delegate.updateProfilePictureUrl(userId, url)
}
