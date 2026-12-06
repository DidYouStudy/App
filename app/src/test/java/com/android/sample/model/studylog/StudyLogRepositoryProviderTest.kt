// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.sample.model.studylog

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import org.junit.After
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.MockedStatic
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.times
import org.mockito.Mockito.`when`

/** Tests lazy Firestore provider creation and test overrides. */
class StudyLogRepositoryProviderTest {
  private lateinit var firebase: MockedStatic<FirebaseFirestore>
  private lateinit var firebaseAuth: MockedStatic<FirebaseAuth>

  /** Installs static Firebase mocks without touching them through the provider. */
  @Before
  fun setUp() {
    StudyLogRepositoryProvider.setRepository(null)
    val firestore = mock(FirebaseFirestore::class.java)
    `when`(firestore.collection("users")).thenReturn(mock(CollectionReference::class.java))
    val auth = mock(FirebaseAuth::class.java)
    firebase = mockStatic(FirebaseFirestore::class.java)
    firebase.`when`<FirebaseFirestore> { FirebaseFirestore.getInstance() }.thenReturn(firestore)
    firebaseAuth = mockStatic(FirebaseAuth::class.java)
    firebaseAuth.`when`<FirebaseAuth> { FirebaseAuth.getInstance() }.thenReturn(auth)
  }

  /** Restores provider state and closes static mocks. */
  @After
  fun tearDown() {
    StudyLogRepositoryProvider.setRepository(null)
    firebase.close()
    firebaseAuth.close()
  }

  /** The default is one lazily created, shared Firestore repository. */
  @Test
  fun defaultRepository_isLazySharedFirestoreInstance() {
    firebase.verifyNoInteractions()
    val first = StudyLogRepositoryProvider.getRepository()

    assertTrue(first is StudyLogRepositoryFirestore)
    assertSame(first, StudyLogRepositoryProvider.getRepository())
    firebase.verify({ FirebaseFirestore.getInstance() }, times(1))
  }

  /** An override is returned and prevents all Firebase initialization. */
  @Test
  fun override_isReturnedWithoutTouchingFirebase() {
    val injected = mock(StudyLogRepository::class.java)
    StudyLogRepositoryProvider.setRepository(injected)

    assertSame(injected, StudyLogRepositoryProvider.getRepository())
    assertSame(injected, StudyLogRepositoryProvider.getRepository())
    firebase.verifyNoInteractions()
    firebaseAuth.verifyNoInteractions()
  }

  /** Clearing an override creates a fresh Firestore default. */
  @Test
  fun clearingOverride_restoresFreshFirestoreDefault() {
    val injected = mock(StudyLogRepository::class.java)
    StudyLogRepositoryProvider.setRepository(injected)
    StudyLogRepositoryProvider.setRepository(null)

    val restored = StudyLogRepositoryProvider.getRepository()
    assertTrue(restored is StudyLogRepositoryFirestore)
    assertNotSame(injected, restored)
  }
}
