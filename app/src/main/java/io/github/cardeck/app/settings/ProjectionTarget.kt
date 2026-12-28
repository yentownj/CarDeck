package io.github.cardeck.app.settings

internal enum class ProjectionTarget(val key: String, val label: String) {
    CarPlay("carplay", "CarPlay 车机"),
    Browser("browser", "浏览器投屏"),
    Yadea("yadea", "雅迪仪表"),
}
