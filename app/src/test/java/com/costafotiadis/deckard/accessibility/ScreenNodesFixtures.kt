package com.costafotiadis.deckard.accessibility

internal const val WIDTH = 1080
internal const val HEIGHT = 2400

internal fun screen(vararg nodes: NodeText, app: String = "com.example") = ScreenNodes(app, WIDTH, HEIGHT, nodes.toList())

internal fun node(
    text: String?,
    description: String? = null,
    top: Int = 100,
    bottom: Int = 200,
    left: Int = 0,
    right: Int = WIDTH,
    depth: Int = 0,
    type: String? = "android.view.View",
    readable: Boolean = true,
    scrolls: Boolean = false,
    withLanguage: String? = null,
    takesKeys: Boolean = false,
    id: String? = null,
    moreAt: Int? = null,
) = NodeText(type, text, description, left, top, right, bottom, depth, readable, scrolls, withLanguage, id = id, takesKeys = takesKeys, moreAt = moreAt)
