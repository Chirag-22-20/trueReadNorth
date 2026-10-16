package com.sujanix.truereadlink.data.model

/**
 * Represents the configuration data used for remote configuration.
 *
 * This data class holds settings and parameters that are fetched from a remote configuration source.
 *
 * @property aak An authorization key or token used for authentication or access control, represented as a [String].
 * @property ask An additional security key or token used for enhanced security, represented as a [String].
 * @property base_url The base URL for the remote service or API endpoint, represented as a [String].
 * @property enable A flag indicating whether the remote configuration is enabled or not, represented as a [Boolean].
 */
data class RemoteConfigData(
    val aak: String, // Authorization key or token
    val ask: String, // Additional security key or token
    val base_url: String, // Base URL for the remote service
    val enable: Boolean // Flag to enable or disable remote configuration
)