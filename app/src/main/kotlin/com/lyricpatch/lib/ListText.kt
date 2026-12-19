package com.lyricpatch.lib

import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON 数组型配置（歌词源、翻译源、白黑名单）统一用 JSONArray 读写。
 * 页面、弹窗、显示文案都走这里，不再自己按逗号 split。
 */
fun splitList(raw: String): List<String> = runCatching {
    val array = JSONArray(raw)
    (0 until array.length()).mapNotNull { i ->
        val value = array.opt(i)
        if (value == null || value == JSONObject.NULL) null
        else value.toString().trim().takeIf { it.isNotEmpty() }
    }
}.getOrDefault(emptyList())

fun joinList(items: List<String>): String = JSONArray().apply {
    items.map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) }
}.toString()

/** 名单类配置在右侧显示成「3 项」 */
fun entriesLabel(raw: String): String {
    val count = splitList(raw).size
    return if (count == 0) "未设置" else "$count 项"
}

/** 设置行右侧显示实际列表：netease, lrclib */
fun listLabel(raw: String): String = splitList(raw).joinToString(", ")
