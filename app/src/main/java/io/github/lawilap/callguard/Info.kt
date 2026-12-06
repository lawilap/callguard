package io.github.lawilap.callguard

/** "(408) 555-1234" for a US number, "+44..." otherwise. */
fun pretty(num: String) = when {
    num.isEmpty() -> "Private number"
    num.length == 10 -> "(${num.take(3)}) ${num.substring(3, 6)}-${num.drop(6)}"
    else -> "+$num"
}
