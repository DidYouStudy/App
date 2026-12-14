// Co-authored-by: GitHub Copilot
// Co-authored-by: Gemini AI Agent
// Co-authored-by: Claude Opus 5.5
package com.android.sample.ui.auth

import com.android.sample.model.auth.AuthRepository
import com.android.sample.model.auth.UserAccount
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Records Google sign-in tokens; the default [signInAction] publishes its user to [currentUser].
 */
class TestAuthRepository : AuthRepository {
  override val isAuthenticated: Boolean
    get() = currentUser.value != null

  override val currentUserId: String?
    get() = currentUser.value?.uid

  override val currentUser = MutableStateFlow<UserAccount?>(null)
  val tokens = mutableListOf<String>()
  var signInAction: suspend (String) -> UserAccount = {
    val user = UserAccount("test-user", "test@example.com", "Test User")
    currentUser.value = user
    user
  }

  override suspend fun signInWithGoogle(idToken: String): UserAccount {
    tokens += idToken
    return signInAction(idToken)
  }

  override suspend fun signOut() {
    currentUser.value = null
  }
}
