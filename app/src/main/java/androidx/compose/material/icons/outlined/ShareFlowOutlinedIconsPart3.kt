package androidx.compose.material.icons.outlined

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

private var _playCircle: ImageVector? = null
public val Icons.Outlined.PlayCircle: ImageVector
  get() {
    _playCircle?.let { return it }
    _playCircle = materialIcon(name = "Outlined.PlayCircle") {
      materialPath {
        moveTo(12.0f, 2.0f)
        curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
        reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
        reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
        reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
        close()
        moveTo(12.0f, 20.0f)
        curveToRelative(-4.41f, 0.0f, -8.0f, -3.59f, -8.0f, -8.0f)
        reflectiveCurveToRelative(3.59f, -8.0f, 8.0f, -8.0f)
        reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
        reflectiveCurveTo(16.41f, 20.0f, 12.0f, 20.0f)
        close()
        moveTo(9.5f, 16.5f)
        lineToRelative(7.0f, -4.5f)
        lineToRelative(-7.0f, -4.5f)
        verticalLineTo(16.5f)
        close()
      }
    }
    return _playCircle!!
  }

private var _sdStorage: ImageVector? = null
public val Icons.Outlined.SdStorage: ImageVector
  get() {
    _sdStorage?.let { return it }
    _sdStorage = materialIcon(name = "Outlined.SdStorage") {
      materialPath {
        moveTo(18.0f, 4.0f)
        verticalLineToRelative(16.0f)
        lineTo(6.0f, 20.0f)
        lineTo(6.0f, 8.83f)
        lineTo(10.83f, 4.0f)
        lineTo(18.0f, 4.0f)
        moveToRelative(0.0f, -2.0f)
        horizontalLineToRelative(-8.0f)
        lineTo(4.0f, 8.0f)
        verticalLineToRelative(12.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(12.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        lineTo(20.0f, 4.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(9.0f, 7.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(4.0f)
        lineTo(9.0f, 11.0f)
        close()
        moveTo(12.0f, 7.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(4.0f)
        horizontalLineToRelative(-2.0f)
        close()
        moveTo(15.0f, 7.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(4.0f)
        horizontalLineToRelative(-2.0f)
        close()
      }
    }
    return _sdStorage!!
  }

private var _security: ImageVector? = null
public val Icons.Outlined.Security: ImageVector
  get() {
    _security?.let { return it }
    _security = materialIcon(name = "Outlined.Security") {
      materialPath {
        moveTo(12.0f, 1.0f)
        lineTo(3.0f, 5.0f)
        verticalLineToRelative(6.0f)
        curveToRelative(0.0f, 5.55f, 3.84f, 10.74f, 9.0f, 12.0f)
        curveToRelative(5.16f, -1.26f, 9.0f, -6.45f, 9.0f, -12.0f)
        lineTo(21.0f, 5.0f)
        lineToRelative(-9.0f, -4.0f)
        close()
        moveTo(12.0f, 11.99f)
        horizontalLineToRelative(7.0f)
        curveToRelative(-0.53f, 4.12f, -3.28f, 7.79f, -7.0f, 8.94f)
        lineTo(12.0f, 12.0f)
        lineTo(5.0f, 12.0f)
        lineTo(5.0f, 6.3f)
        lineToRelative(7.0f, -3.11f)
        verticalLineToRelative(8.8f)
        close()
      }
    }
    return _security!!
  }

private var _smartphone: ImageVector? = null
public val Icons.Outlined.Smartphone: ImageVector
  get() {
    _smartphone?.let { return it }
    _smartphone = materialIcon(name = "Outlined.Smartphone") {
      materialPath {
        moveTo(17.0f, 1.01f)
        lineTo(7.0f, 1.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(18.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(10.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineTo(3.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -1.99f, -2.0f, -1.99f)
        close()
        moveTo(17.0f, 19.0f)
        horizontalLineTo(7.0f)
        verticalLineTo(5.0f)
        horizontalLineToRelative(10.0f)
        verticalLineToRelative(14.0f)
        close()
      }
    }
    return _smartphone!!
  }

private var _starOutline: ImageVector? = null
public val Icons.Outlined.StarOutline: ImageVector
  get() {
    _starOutline?.let { return it }
    _starOutline = materialIcon(name = "Outlined.StarOutline") {
      materialPath {
        moveTo(22.0f, 9.24f)
        lineToRelative(-7.19f, -0.62f)
        lineTo(12.0f, 2.0f)
        lineTo(9.19f, 8.63f)
        lineTo(2.0f, 9.24f)
        lineToRelative(5.46f, 4.73f)
        lineTo(5.82f, 21.0f)
        lineTo(12.0f, 17.27f)
        lineTo(18.18f, 21.0f)
        lineToRelative(-1.63f, -7.03f)
        lineTo(22.0f, 9.24f)
        close()
        moveTo(12.0f, 15.4f)
        lineToRelative(-3.76f, 2.27f)
        lineToRelative(1.0f, -4.28f)
        lineToRelative(-3.32f, -2.88f)
        lineToRelative(4.38f, -0.38f)
        lineTo(12.0f, 6.1f)
        lineToRelative(1.71f, 4.04f)
        lineToRelative(4.38f, 0.38f)
        lineToRelative(-3.32f, 2.88f)
        lineToRelative(1.0f, 4.28f)
        lineTo(12.0f, 15.4f)
        close()
      }
    }
    return _starOutline!!
  }

private var _storage: ImageVector? = null
public val Icons.Outlined.Storage: ImageVector
  get() {
    _storage?.let { return it }
    _storage = materialIcon(name = "Outlined.Storage") {
      materialPath {
        moveTo(2.0f, 20.0f)
        horizontalLineToRelative(20.0f)
        verticalLineToRelative(-4.0f)
        lineTo(2.0f, 16.0f)
        verticalLineToRelative(4.0f)
        close()
        moveTo(4.0f, 17.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        lineTo(4.0f, 19.0f)
        verticalLineToRelative(-2.0f)
        close()
        moveTo(2.0f, 4.0f)
        verticalLineToRelative(4.0f)
        horizontalLineToRelative(20.0f)
        lineTo(22.0f, 4.0f)
        lineTo(2.0f, 4.0f)
        close()
        moveTo(6.0f, 7.0f)
        lineTo(4.0f, 7.0f)
        lineTo(4.0f, 5.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        close()
        moveTo(2.0f, 14.0f)
        horizontalLineToRelative(20.0f)
        verticalLineToRelative(-4.0f)
        lineTo(2.0f, 10.0f)
        verticalLineToRelative(4.0f)
        close()
        moveTo(4.0f, 11.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        lineTo(4.0f, 13.0f)
        verticalLineToRelative(-2.0f)
        close()
      }
    }
    return _storage!!
  }

private var _swapHoriz: ImageVector? = null
public val Icons.Outlined.SwapHoriz: ImageVector
  get() {
    _swapHoriz?.let { return it }
    _swapHoriz = materialIcon(name = "Outlined.SwapHoriz") {
      materialPath {
        moveTo(6.99f, 11.0f)
        lineTo(3.0f, 15.0f)
        lineToRelative(3.99f, 4.0f)
        verticalLineToRelative(-3.0f)
        horizontalLineTo(14.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineTo(6.99f)
        verticalLineToRelative(-3.0f)
        close()
        moveTo(21.0f, 9.0f)
        lineToRelative(-3.99f, -4.0f)
        verticalLineToRelative(3.0f)
        horizontalLineTo(10.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(7.01f)
        verticalLineToRelative(3.0f)
        lineTo(21.0f, 9.0f)
        close()
      }
    }
    return _swapHoriz!!
  }

private var _swapVert: ImageVector? = null
public val Icons.Outlined.SwapVert: ImageVector
  get() {
    _swapVert?.let { return it }
    _swapVert = materialIcon(name = "Outlined.SwapVert") {
      materialPath {
        moveTo(16.0f, 17.01f)
        lineTo(16.0f, 10.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(7.01f)
        horizontalLineToRelative(-3.0f)
        lineTo(15.0f, 21.0f)
        lineToRelative(4.0f, -3.99f)
        horizontalLineToRelative(-3.0f)
        close()
        moveTo(9.0f, 3.0f)
        lineTo(5.0f, 6.99f)
        horizontalLineToRelative(3.0f)
        lineTo(8.0f, 14.0f)
        horizontalLineToRelative(2.0f)
        lineTo(10.0f, 6.99f)
        horizontalLineToRelative(3.0f)
        lineTo(9.0f, 3.0f)
        close()
        moveTo(16.0f, 17.01f)
        lineTo(16.0f, 10.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(7.01f)
        horizontalLineToRelative(-3.0f)
        lineTo(15.0f, 21.0f)
        lineToRelative(4.0f, -3.99f)
        horizontalLineToRelative(-3.0f)
        close()
        moveTo(9.0f, 3.0f)
        lineTo(5.0f, 6.99f)
        horizontalLineToRelative(3.0f)
        lineTo(8.0f, 14.0f)
        horizontalLineToRelative(2.0f)
        lineTo(10.0f, 6.99f)
        horizontalLineToRelative(3.0f)
        lineTo(9.0f, 3.0f)
        close()
      }
    }
    return _swapVert!!
  }

private var _systemUpdate: ImageVector? = null
public val Icons.Outlined.SystemUpdate: ImageVector
  get() {
    _systemUpdate?.let { return it }
    _systemUpdate = materialIcon(name = "Outlined.SystemUpdate") {
      materialPath {
        moveTo(17.0f, 1.01f)
        lineTo(7.0f, 1.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(18.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(10.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        lineTo(19.0f, 3.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -1.99f, -2.0f, -1.99f)
        close()
        moveTo(17.0f, 19.0f)
        lineTo(7.0f, 19.0f)
        lineTo(7.0f, 5.0f)
        horizontalLineToRelative(10.0f)
        verticalLineToRelative(14.0f)
        close()
        moveTo(16.0f, 13.0f)
        horizontalLineToRelative(-3.0f)
        lineTo(13.0f, 8.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(5.0f)
        lineTo(8.0f, 13.0f)
        lineToRelative(4.0f, 4.0f)
        lineToRelative(4.0f, -4.0f)
        close()
      }
    }
    return _systemUpdate!!
  }

private var _tabletAndroid: ImageVector? = null
public val Icons.Outlined.TabletAndroid: ImageVector
  get() {
    _tabletAndroid?.let { return it }
    _tabletAndroid = materialIcon(name = "Outlined.TabletAndroid") {
      materialPath {
        moveTo(18.0f, 0.0f)
        lineTo(6.0f, 0.0f)
        curveTo(4.34f, 0.0f, 3.0f, 1.34f, 3.0f, 3.0f)
        verticalLineToRelative(18.0f)
        curveToRelative(0.0f, 1.66f, 1.34f, 3.0f, 3.0f, 3.0f)
        horizontalLineToRelative(12.0f)
        curveToRelative(1.66f, 0.0f, 3.0f, -1.34f, 3.0f, -3.0f)
        lineTo(21.0f, 3.0f)
        curveToRelative(0.0f, -1.66f, -1.34f, -3.0f, -3.0f, -3.0f)
        close()
        moveTo(14.0f, 22.0f)
        horizontalLineToRelative(-4.0f)
        verticalLineToRelative(-1.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(1.0f)
        close()
        moveTo(19.25f, 19.0f)
        lineTo(4.75f, 19.0f)
        lineTo(4.75f, 3.0f)
        horizontalLineToRelative(14.5f)
        verticalLineToRelative(16.0f)
        close()
      }
    }
    return _tabletAndroid!!
  }

private var _timeline: ImageVector? = null
public val Icons.Outlined.Timeline: ImageVector
  get() {
    _timeline?.let { return it }
    _timeline = materialIcon(name = "Outlined.Timeline") {
      materialPath {
        moveTo(23.0f, 8.0f)
        curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
        curveToRelative(-0.18f, 0.0f, -0.35f, -0.02f, -0.51f, -0.07f)
        lineToRelative(-3.56f, 3.55f)
        curveTo(16.98f, 13.64f, 17.0f, 13.82f, 17.0f, 14.0f)
        curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
        reflectiveCurveToRelative(-2.0f, -0.9f, -2.0f, -2.0f)
        curveToRelative(0.0f, -0.18f, 0.02f, -0.36f, 0.07f, -0.52f)
        lineToRelative(-2.55f, -2.55f)
        curveTo(10.36f, 10.98f, 10.18f, 11.0f, 10.0f, 11.0f)
        curveToRelative(-0.18f, 0.0f, -0.36f, -0.02f, -0.52f, -0.07f)
        lineToRelative(-4.55f, 4.56f)
        curveTo(4.98f, 15.65f, 5.0f, 15.82f, 5.0f, 16.0f)
        curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
        reflectiveCurveToRelative(-2.0f, -0.9f, -2.0f, -2.0f)
        reflectiveCurveToRelative(0.9f, -2.0f, 2.0f, -2.0f)
        curveToRelative(0.18f, 0.0f, 0.35f, 0.02f, 0.51f, 0.07f)
        lineToRelative(4.56f, -4.55f)
        curveTo(8.02f, 9.36f, 8.0f, 9.18f, 8.0f, 9.0f)
        curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
        reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
        curveToRelative(0.0f, 0.18f, -0.02f, 0.36f, -0.07f, 0.52f)
        lineToRelative(2.55f, 2.55f)
        curveTo(14.64f, 12.02f, 14.82f, 12.0f, 15.0f, 12.0f)
        curveToRelative(0.18f, 0.0f, 0.36f, 0.02f, 0.52f, 0.07f)
        lineToRelative(3.55f, -3.56f)
        curveTo(19.02f, 8.35f, 19.0f, 8.18f, 19.0f, 8.0f)
        curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
        reflectiveCurveTo(23.0f, 6.9f, 23.0f, 8.0f)
        close()
      }
    }
    return _timeline!!
  }
