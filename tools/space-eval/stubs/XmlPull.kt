package org.xmlpull.v1

interface XmlPullParser {
    val eventType: Int
    val name: String
    val text: String?
    fun next(): Int
    fun getAttributeValue(namespace: String?, name: String): String?
    fun setInput(reader: java.io.Reader)
    companion object { const val END_DOCUMENT = 1; const val START_TAG = 2; const val END_TAG = 3; const val TEXT = 4 }
}
abstract class XmlPullParserFactory {
    abstract fun newPullParser(): XmlPullParser
    companion object { fun newInstance(): XmlPullParserFactory = throw UnsupportedOperationException() }
}
