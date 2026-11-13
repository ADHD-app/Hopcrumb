package app.hopcrumb.platform

import app.hopcrumb.core.domain.port.IdGenerator
import kotlin.uuid.Uuid

/** Random version-4 UUID strings for every entity id. */
object UuidGenerator : IdGenerator {
    override fun newId(): String = Uuid.random().toString()
}
