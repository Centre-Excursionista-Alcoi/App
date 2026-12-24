package org.centrexcursionistalcoi.app.integration.femecv

open class FEMECVException(message: String?): Exception(message)

/**
 * FEMECV answered the login with an error about the username or the password, so they are wrong (or were changed).
 * Unlike any other [FEMECVException], which may be FEMECV being down or changing its pages, retrying with the same
 * credentials will fail again.
 */
class FEMECVInvalidCredentialsException(message: String?): FEMECVException(message)

/**
 * FEMECV doesn't let the server in (its firewall's bot challenge, a block, a rate limit) or is down. Nothing is known
 * about the credentials, and trying again right away won't help.
 */
class FEMECVUnavailableException(message: String?): FEMECVException(message)
