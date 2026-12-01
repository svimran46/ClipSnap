package com.clipsnap.app

/**
 * Parses what the user types into one or more ranges.
 * Accepts: "0:15 to 0:20", "0:15-0:20", "15 - 20", "1:02:03 to 1:02:30",
 * and several at once: "0:15 to 0:20, 1:00 to 1:10".
 */
object TimeRange {
    private val time = """\d{1,2}(?::\d{1,2}){0,2}"""
    private val pair = Regex("""($time)\s*(?:to|till|until|-|–|—|~|>)\s*($time)""", RegexOption.IGNORE_CASE)

    fun parse(input: String): Result<List<Pair<Int, Int>>> {
        val ranges = pair.findAll(input).map { toSec(it.groupValues[1]) to toSec(it.groupValues[2]) }.toList()
        if (ranges.isEmpty()) return Result.failure(IllegalArgumentException("Type it like 0:15 to 0:20"))
        ranges.forEach { (a, b) ->
            if (b <= a) return Result.failure(IllegalArgumentException("End must be after start (${Engine.fmt(a)} → ${Engine.fmt(b)})"))
        }
        return Result.success(ranges)
    }

    private fun toSec(t: String): Int = t.split(":").fold(0) { acc, p -> acc * 60 + p.toInt() }
}
