/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.974581
+ Revised: 	2026/12/01 11:18:06.974581
*/

/*
 * Production or development: decides the colour of the server switch so a
 * change never lands on the wrong panel. Drawn by :ui (ServerSwitch).
 */
package com.breren.renar.admin.model.servers

/** Which kind of panel a server is. */
enum class ServerKind {
    PRODUCTION,
    DEVELOPMENT,
    ;

    companion object {
        private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        private val LOCAL_HOSTS = setOf("localhost", "10.0.2.2")
        private val DEV_WORDS = setOf("dev", "development", "local", "staging", "test")

        /**
         * Development when the server speaks plain http, is a local name or an IP
         * address, or has a host label such as `dev` (`dev.example.com`,
         * `api-dev.example.com`); production otherwise.
         */
        fun of(address: ServerAddress): ServerKind {
            val host = address.host
            val labels = host.split('.', '-')
            val isLocal = host in LOCAL_HOSTS || IPV4.matches(host) || host.startsWith("[")
            val isDevelopment = !address.isHttps || isLocal || labels.any { it in DEV_WORDS }
            return if (isDevelopment) DEVELOPMENT else PRODUCTION
        }
    }
}
