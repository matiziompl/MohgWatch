package com.mohgwatch.core.model

/** Glucose data sources; the user picks one manually, there is no automatic fallback. */
enum class DataSource(val displayName: String) {
    LIBRE_LINK_UP("LibreLinkUp"),
    XDRIP("xDrip+")
}
