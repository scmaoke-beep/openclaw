package ai.openclaw.app

import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import org.junit.Test

// Throwaway proof (never merged): the fixed test body from ProviderAuthControllerTest, 2000 times in one JVM.
// Always fails at the end so the counts appear in the CI log (only failures are logged).
class ProviderBindSyncLaunchProof {
  @Test
  fun fixedBodyLoop() {
    val address = InetAddress.getByName("127.0.0.1")
    val iterations = 2000
    var relaunched = 0
    var failures = 0
    repeat(iterations) {
      var launches = 0
      val (port, callbacks, binding) =
        (1..20).firstNotNullOfOrNull {
          launches++
          val port = ServerSocket(0, 1, address).use { it.localPort }
          val callbacks = LinkedBlockingQueue<Runnable>()
          val caller = Executor { callbacks.add(it) }.asCoroutineDispatcher()
          val binding = CoroutineScope(caller).launch(start = CoroutineStart.UNDISPATCHED) { bindLoopbackRedirect(port)?.close() }
          Triple(port, callbacks, binding).takeUnless { binding.isCompleted }
        } ?: error("bindLoopbackRedirect finished before the caller suspended in 20 launches")
      if (launches > 1) relaunched++
      val resume = callbacks.poll(30, TimeUnit.SECONDS)
      if (resume == null) {
        failures++
        return@repeat
      }
      binding.cancel()
      resume.run()
      if (!binding.isCompleted) failures++
      try {
        ServerSocket(port, 1, address).close()
      } catch (_: Exception) {
        failures++
      }
    }
    throw AssertionError("PROOF-REPORT iterations=$iterations failures=$failures relaunched=$relaunched")
  }
}
