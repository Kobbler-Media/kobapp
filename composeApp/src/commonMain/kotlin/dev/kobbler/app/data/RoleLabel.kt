package dev.kobbler.app.data

fun roleLabel(role: String, isKids: Boolean): String = when {
    isKids -> "Kids profile"
    role == "admin" -> "Admin"
    role == "contributor" -> "Manager"
    else -> "Member"
}
