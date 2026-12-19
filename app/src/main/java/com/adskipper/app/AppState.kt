package com.adskipper.app

/** حالة مشتركة بسيطة بين الواجهة والخدمات (كلها في نفس العملية). */
object AppState {
    /** true أثناء ظهور أي شاشة من التطبيق. */
    @Volatile
    var uiVisible: Boolean = false

    /** true أثناء عمل خدمة المراقبة/التقاط الشاشة. */
    @Volatile
    var captureRunning: Boolean = false
}
