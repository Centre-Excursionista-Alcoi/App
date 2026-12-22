package org.centrexcursionistalcoi.app.routes

import io.ktor.resources.Resource
import kotlinx.serialization.SerialName

/**
 * The server's API, as type-safe [Resource]s shared by the server's routes and the app's requests.
 */
object Api {
    @Resource("/auth")
    class Auth {
        @Resource("login")
        class Login(val parent: Auth = Auth())

        @Resource("webauthn/verify")
        class WebAuthnVerify(val parent: Auth = Auth())

        @Resource("refresh")
        class Refresh(val parent: Auth = Auth())

        @Resource("logout")
        class Logout(val parent: Auth = Auth())

        /**
         * Signing in with a passkey in the user's browser, for apps that can't use passkeys themselves (desktop):
         * `POST` starts a [org.centrexcursionistalcoi.app.data.BrowserLoginRequest], and the browser page
         * (`/browser-login`) completes it. The app is told through SSE (`/auth/browser/{id}/events`, not a
         * resource: Ktor has none for SSE) and then redeems the tokens.
         */
        @Resource("browser")
        class Browser(val parent: Auth = Auth()) {
            /** Called by the browser page once the user has signed in with their passkey. */
            @Resource("{id}/complete")
            class Complete(val id: String, val parent: Browser = Browser())

            /** Called by the app once told the login was approved, to get the tokens. */
            @Resource("{id}/redeem")
            class Redeem(val id: String, val parent: Browser = Browser())
        }
    }

    /**
     * The page that sends the user to pay (`GET /pay?id=...`), opened in a browser: the form of a provider can't be
     * sent from the app. Not an API route, a web page (see `WEB_ONLY_PATHS`).
     */
    @Resource("/pay")
    class PaymentLaunch(val id: String? = null)

    /** Called by payment providers, not by the app. */
    @Resource("/payments")
    class Payments {
        /** Redsys reports the result of a payment here (form-encoded, signed). */
        @Resource("redsys/notification")
        class RedsysNotification(val parent: Payments = Payments())

        /**
         * Admins: the audit log of the payments gateway, oldest first. Filter by [transaction] or by the provider's
         * [reference] (its key); [limit] caps the entries (the latest ones are kept).
         */
        @Resource("audit")
        class Audit(
            val parent: Payments = Payments(),
            val transaction: String? = null,
            val reference: String? = null,
            val limit: Int? = null,
        )
    }

    @Resource("/register")
    class Register {
        /** Emails the code that proves the email is the user's, needed to register. */
        @Resource("verification")
        class Verification(val parent: Register = Register())

        /** Registers an account that signs in with a passkey. */
        @Resource("passkey")
        class Passkey(val parent: Register = Register()) {
            @Resource("options")
            class Options(val parent: Passkey = Passkey())
        }
    }

    @Resource("/lost_password")
    class LostPassword(@SerialName("redirect_to") val redirectTo: String? = null)

    /** The password reset web page (`GET`), and the reset itself (`POST`). The parameters are only used by the page. */
    @Resource("/reset_password")
    class ResetPassword(
        @SerialName("request_id") val requestId: String? = null,
        val error: String? = null,
        val success: String? = null,
    )

    @Resource("/delete_account")
    class DeleteAccount

    @Resource("/generate-restore-challenge")
    class GenerateRestoreChallenge

    @Resource("/generate-auth-challenge")
    class GenerateAuthChallenge

    @Resource("/register-restore-key")
    class RegisterRestoreKey

    @Resource("/info")
    class Info

    @Resource("/download")
    class Download {
        @Resource("{uuid}")
        class Id(val uuid: String, val parent: Download = Download())
    }

    @Resource("/profile")
    class Profile {
        /** How the user signs in: their password and passkeys. */
        @Resource("security")
        class Security(val parent: Profile = Profile())

        @Resource("passkeys")
        class Passkeys(val parent: Profile = Profile()) {
            @Resource("options")
            class Options(val parent: Passkeys = Passkeys())

            @Resource("{id}")
            class Id(val id: String, val parent: Passkeys = Passkeys())
        }

        @Resource("password")
        class Password(val parent: Profile = Profile())

        @Resource("lendingSignUp")
        class LendingSignUp(val parent: Profile = Profile())

        /** The preferences of the user, like their language. */
        @Resource("preferences")
        class Preferences(val parent: Profile = Profile())

        @Resource("insurances")
        class Insurances(val parent: Profile = Profile())

        @Resource("femecvSync")
        class FEMECVSync(val parent: Profile = Profile()) {
            @Resource("image")
            class Image(val parent: FEMECVSync = FEMECVSync()) {
                @Resource("{year}")
                class ByYear(val year: Int, val parent: Image = Image())
            }

            @Resource("sync")
            class Sync(val parent: FEMECVSync = FEMECVSync())
        }

        @Resource("fcmToken")
        class FCMToken(val parent: Profile = Profile()) {
            @Resource("{token}")
            class ByToken(val token: String, val parent: FCMToken = FCMToken())
        }
    }

    @Resource("/departments")
    class Departments {
        @Resource("{id}")
        class Id(val id: String, val parent: Departments = Departments()) {
            @Resource("join")
            class Join(val parent: Id)

            @Resource("leave")
            class Leave(val parent: Id) {
                @Resource("{sub}")
                class Member(val sub: String, val parent: Leave)
            }

            @Resource("members")
            class Members(val parent: Id) {
                @Resource("{memberId}/roles")
                class Roles(val memberId: String, val parent: Members)
            }

            @Resource("confirm/{requestId}")
            class Confirm(val requestId: String, val parent: Id)

            @Resource("deny/{requestId}")
            class Deny(val requestId: String, val parent: Id)

            @Resource("qualifications")
            class Qualifications(val parent: Id)

            /** Only the members whose name contains [q], if given, and at most [limit] of them. */
            @Resource("roster")
            class Roster(val parent: Id, val q: String? = null, val limit: String? = null)
        }

        companion object {
            val resources = EntityResources(serializer(), Id.serializer(), Departments(), ::Id, Id::id)
        }
    }

    @Resource("/events")
    class Events {
        @Resource("{id}")
        class Id(val id: String, val parent: Events = Events()) {
            @Resource("confirm")
            class Confirm(val parent: Id)

            @Resource("reject")
            class Reject(val parent: Id)
        }

        @Resource("calendar")
        class Calendar(val parent: Events = Events())

        companion object {
            val resources = EntityResources(serializer(), Id.serializer(), Events(), ::Id, Id::id)
        }
    }

    @Resource("/posts")
    class Posts {
        @Resource("{id}")
        class Id(val id: String, val parent: Posts = Posts())

        companion object {
            val resources = EntityResources(serializer(), Id.serializer(), Posts(), ::Id, Id::id)
        }
    }

    @Resource("/inventory")
    class Inventory {
        @Resource("types")
        class Types(val parent: Inventory = Inventory()) {
            @Resource("{id}")
            class Id(val id: String, val parent: Types = Types()) {
                @Resource("allocate")
                class Allocate(val parent: Id)
            }

            companion object {
                val resources = EntityResources(serializer(), Id.serializer(), Types(), { Id(it) }, Id::id)
            }
        }

        @Resource("items")
        class Items(val parent: Inventory = Inventory()) {
            @Resource("{id}")
            class Id(val id: String, val parent: Items = Items())

            companion object {
                val resources = EntityResources(serializer(), Id.serializer(), Items(), { Id(it) }, Id::id)
            }
        }

        @Resource("lendings")
        class Lendings(val parent: Inventory = Inventory()) {
            @Resource("{id}")
            class Id(val id: String, val parent: Lendings = Lendings()) {
                @Resource("cancel")
                class Cancel(val parent: Id)

                @Resource("confirm")
                class Confirm(val parent: Id)

                @Resource("pickup")
                class Pickup(val parent: Id)

                @Resource("return")
                class Return(val parent: Id)

                @Resource("skip_memory")
                class SkipMemory(val parent: Id)
            }

            companion object {
                val resources = EntityResources(serializer(), Id.serializer(), Lendings(), { Id(it) }, Id::id)
            }
        }
    }

    @Resource("/spaces")
    class Spaces {
        @Resource("{id}")
        class Id(val id: String, val parent: Spaces = Spaces()) {
            /** The nights of the space that are taken (no personal data). */
            @Resource("occupancy")
            class Occupancy(val parent: Id)
        }

        companion object {
            val resources = EntityResources(serializer(), Id.serializer(), Spaces(), ::Id, Id::id)
        }
    }

    @Resource("/space_key_types")
    class SpaceKeyTypes {
        @Resource("{id}")
        class Id(val id: String, val parent: SpaceKeyTypes = SpaceKeyTypes())

        companion object {
            val resources = EntityResources(serializer(), Id.serializer(), SpaceKeyTypes(), ::Id, Id::id)
        }
    }

    @Resource("/space_keys")
    class SpaceKeys {
        @Resource("{id}")
        class Id(val id: String, val parent: SpaceKeys = SpaceKeys())

        companion object {
            val resources = EntityResources(serializer(), Id.serializer(), SpaceKeys(), ::Id, Id::id)
        }
    }

    @Resource("/space_lendings")
    class SpaceLendings {
        @Resource("{id}")
        class Id(val id: String, val parent: SpaceLendings = SpaceLendings()) {
            @Resource("cancel")
            class Cancel(val parent: Id)

            @Resource("attendees")
            class Attendees(val parent: Id)

            @Resource("report")
            class Report(val parent: Id)

            @Resource("payment_proof")
            class PaymentProof(val parent: Id)

            @Resource("payment")
            class Payment(val parent: Id)

            /** The user pays the lending online: starts a payment and answers where to open to complete it. */
            @Resource("pay")
            class Pay(val parent: Id)

            /** Admins: the audit log of every online payment of the lending, oldest first. */
            @Resource("payment_audit")
            class PaymentAudit(val parent: Id)

            /** A manager returns the money of a lending that was paid online. */
            @Resource("refund")
            class Refund(val parent: Id)

            /** A manager hands the keys over: from then on the lending cannot be changed. */
            @Resource("pickup")
            class Pickup(val parent: Id)

            /** A manager takes the keys back. */
            @Resource("return")
            class Return(val parent: Id)
        }

        companion object {
            val resources = EntityResources(serializer(), Id.serializer(), SpaceLendings(), ::Id, Id::id)
        }
    }

    /**
     * Everything the app keeps a copy of, in a single request. For each section, the time (in milliseconds) it was
     * last synced can be sent as a query parameter named by its key (see `SyncRoutes` in the server).
     */
    @Resource("/sync")
    class Sync

    @Resource("/memories")
    class Memories {
        @Resource("{id}")
        class Id(val id: String, val parent: Memories = Memories())

        companion object {
            val resources = EntityResources(serializer(), Id.serializer(), Memories(), ::Id, Id::id)
        }
    }

    @Resource("/users")
    class Users {
        @Resource("{sub}")
        class Sub(val sub: String, val parent: Users = Users()) {
            @Resource("promote")
            class Promote(val parent: Sub)
        }

        companion object {
            val resources = EntityResources(serializer(), Sub.serializer(), Users(), ::Sub, Sub::sub)
        }
    }

    @Resource("/members")
    class Members {
        /** Not served: members can only be listed. Only here for [resources]. */
        @Resource("{id}")
        class Id(val id: String, val parent: Members = Members())

        companion object {
            val resources = EntityResources(serializer(), Id.serializer(), Members(), ::Id, Id::id)
        }
    }

    @Resource("/qualifications")
    class Qualifications {
        @Resource("{id}")
        class Id(val id: String, val parent: Qualifications = Qualifications()) {
            @Resource("grants")
            class Grants(val parent: Id) {
                @Resource("{sub}")
                class Sub(val sub: String, val parent: Grants)
            }
        }
    }
}
