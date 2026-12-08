/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 19:45:47.995369
+ Revised: 	2026/12/08 19:45:47.995369
*/

/*
 * A logger for the platform's JVM tests that keeps nothing.
 */
package com.breren.renar.admin.platform.network

import com.breren.renar.admin.model.logging.LogSink
import com.breren.renar.admin.model.logging.Logger

/** Logs to nowhere. */
val quietLog = Logger("test", LogSink { })
