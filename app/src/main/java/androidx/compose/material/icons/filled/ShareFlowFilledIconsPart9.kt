package androidx.compose.material.icons.filled

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

private var _skipNext: ImageVector? = null
public val Icons.Filled.SkipNext: ImageVector
  get() {
    _skipNext?.let { return it }
    _skipNext = materialIcon(name = "Filled.SkipNext") {
      materialPath {
        moveTo(6.0f, 18.0f)
        lineToRelative(8.5f, -6.0f)
        lineTo(6.0f, 6.0f)
        verticalLineToRelative(12.0f)
        close()
        moveTo(16.0f, 6.0f)
        verticalLineToRelative(12.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(6.0f)
        horizontalLineToRelative(-2.0f)
        close()
      }
    }
    return _skipNext!!
  }

private var _skipPrevious: ImageVector? = null
public val Icons.Filled.SkipPrevious: ImageVector
  get() {
    _skipPrevious?.let { return it }
    _skipPrevious = materialIcon(name = "Filled.SkipPrevious") {
      materialPath {
        moveTo(6.0f, 6.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(12.0f)
        lineTo(6.0f, 18.0f)
        close()
        moveTo(9.5f, 12.0f)
        lineToRelative(8.5f, 6.0f)
        lineTo(18.0f, 6.0f)
        close()
      }
    }
    return _skipPrevious!!
  }

private var _speed: ImageVector? = null
public val Icons.Filled.Speed: ImageVector
  get() {
    _speed?.let { return it }
    _speed = materialIcon(name = "Filled.Speed") {
      materialPath {
        moveTo(20.38f, 8.57f)
        lineToRelative(-1.23f, 1.85f)
        arcToRelative(8.0f, 8.0f, 0.0f, false, true, -0.22f, 7.58f)
        lineTo(5.07f, 18.0f)
        arcTo(8.0f, 8.0f, 0.0f, false, true, 15.58f, 6.85f)
        lineToRelative(1.85f, -1.23f)
        arcTo(10.0f, 10.0f, 0.0f, false, false, 3.35f, 19.0f)
        arcToRelative(2.0f, 2.0f, 0.0f, false, false, 1.72f, 1.0f)
        horizontalLineToRelative(13.85f)
        arcToRelative(2.0f, 2.0f, 0.0f, false, false, 1.74f, -1.0f)
        arcToRelative(10.0f, 10.0f, 0.0f, false, false, -0.27f, -10.44f)
        close()
        moveTo(10.59f, 15.41f)
        arcToRelative(2.0f, 2.0f, 0.0f, false, false, 2.83f, 0.0f)
        lineToRelative(5.66f, -8.49f)
        lineToRelative(-8.49f, 5.66f)
        arcToRelative(2.0f, 2.0f, 0.0f, false, false, 0.0f, 2.83f)
        close()
      }
    }
    return _speed!!
  }

private var _stopCircle: ImageVector? = null
public val Icons.Filled.StopCircle: ImageVector
  get() {
    _stopCircle?.let { return it }
    _stopCircle = materialIcon(name = "Filled.StopCircle") {
      materialPath {
        moveTo(12.0f, 2.0f)
        curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
        curveToRelative(0.0f, 5.52f, 4.48f, 10.0f, 10.0f, 10.0f)
        reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
        curveTo(22.0f, 6.48f, 17.52f, 2.0f, 12.0f, 2.0f)
        close()
        moveTo(16.0f, 16.0f)
        horizontalLineTo(8.0f)
        verticalLineTo(8.0f)
        horizontalLineToRelative(8.0f)
        verticalLineTo(16.0f)
        close()
      }
    }
    return _stopCircle!!
  }

private var _storage: ImageVector? = null
public val Icons.Filled.Storage: ImageVector
  get() {
    _storage?.let { return it }
    _storage = materialIcon(name = "Filled.Storage") {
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

private var _subtitles: ImageVector? = null
public val Icons.Filled.Subtitles: ImageVector
  get() {
    _subtitles?.let { return it }
    _subtitles = materialIcon(name = "Filled.Subtitles") {
      materialPath {
        moveTo(20.0f, 4.0f)
        lineTo(4.0f, 4.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(12.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(16.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        lineTo(22.0f, 6.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(4.0f, 12.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(2.0f)
        lineTo(4.0f, 14.0f)
        verticalLineToRelative(-2.0f)
        close()
        moveTo(14.0f, 18.0f)
        lineTo(4.0f, 18.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(10.0f)
        verticalLineToRelative(2.0f)
        close()
        moveTo(20.0f, 18.0f)
        horizontalLineToRelative(-4.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(2.0f)
        close()
        moveTo(20.0f, 14.0f)
        lineTo(10.0f, 14.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(10.0f)
        verticalLineToRelative(2.0f)
        close()
      }
    }
    return _subtitles!!
  }

private var _swapHoriz: ImageVector? = null
public val Icons.Filled.SwapHoriz: ImageVector
  get() {
    _swapHoriz?.let { return it }
    _swapHoriz = materialIcon(name = "Filled.SwapHoriz") {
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
public val Icons.Filled.SwapVert: ImageVector
  get() {
    _swapVert?.let { return it }
    _swapVert = materialIcon(name = "Filled.SwapVert") {
      materialPath {
        moveTo(16.0f, 17.01f)
        verticalLineTo(10.0f)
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
        verticalLineTo(14.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(6.99f)
        horizontalLineToRelative(3.0f)
        lineTo(9.0f, 3.0f)
        close()
      }
    }
    return _swapVert!!
  }

private var _sync: ImageVector? = null
public val Icons.Filled.Sync: ImageVector
  get() {
    _sync?.let { return it }
    _sync = materialIcon(name = "Filled.Sync") {
      materialPath {
        moveTo(12.0f, 4.0f)
        lineTo(12.0f, 1.0f)
        lineTo(8.0f, 5.0f)
        lineToRelative(4.0f, 4.0f)
        lineTo(12.0f, 6.0f)
        curveToRelative(3.31f, 0.0f, 6.0f, 2.69f, 6.0f, 6.0f)
        curveToRelative(0.0f, 1.01f, -0.25f, 1.97f, -0.7f, 2.8f)
        lineToRelative(1.46f, 1.46f)
        curveTo(19.54f, 15.03f, 20.0f, 13.57f, 20.0f, 12.0f)
        curveToRelative(0.0f, -4.42f, -3.58f, -8.0f, -8.0f, -8.0f)
        close()
        moveTo(12.0f, 18.0f)
        curveToRelative(-3.31f, 0.0f, -6.0f, -2.69f, -6.0f, -6.0f)
        curveToRelative(0.0f, -1.01f, 0.25f, -1.97f, 0.7f, -2.8f)
        lineTo(5.24f, 7.74f)
        curveTo(4.46f, 8.97f, 4.0f, 10.43f, 4.0f, 12.0f)
        curveToRelative(0.0f, 4.42f, 3.58f, 8.0f, 8.0f, 8.0f)
        verticalLineToRelative(3.0f)
        lineToRelative(4.0f, -4.0f)
        lineToRelative(-4.0f, -4.0f)
        verticalLineToRelative(3.0f)
        close()
      }
    }
    return _sync!!
  }

private var _syncAlt: ImageVector? = null
public val Icons.Filled.SyncAlt: ImageVector
  get() {
    _syncAlt?.let { return it }
    _syncAlt = materialIcon(name = "Filled.SyncAlt") {
      materialPath {
        moveTo(18.0f, 12.0f)
        lineToRelative(4.0f, -4.0f)
        lineToRelative(-4.0f, -4.0f)
        lineToRelative(0.0f, 3.0f)
        lineToRelative(-15.0f, 0.0f)
        lineToRelative(0.0f, 2.0f)
        lineToRelative(15.0f, 0.0f)
        close()
      }
      materialPath {
        moveTo(6.0f, 12.0f)
        lineToRelative(-4.0f, 4.0f)
        lineToRelative(4.0f, 4.0f)
        lineToRelative(0.0f, -3.0f)
        lineToRelative(15.0f, 0.0f)
        lineToRelative(0.0f, -2.0f)
        lineToRelative(-15.0f, 0.0f)
        close()
      }
    }
    return _syncAlt!!
  }

private var _systemUpdate: ImageVector? = null
public val Icons.Filled.SystemUpdate: ImageVector
  get() {
    _systemUpdate?.let { return it }
    _systemUpdate = materialIcon(name = "Filled.SystemUpdate") {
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

private var _uploadFile: ImageVector? = null
public val Icons.Filled.UploadFile: ImageVector
  get() {
    _uploadFile?.let { return it }
    _uploadFile = materialIcon(name = "Filled.UploadFile") {
      materialPath {
        moveTo(14.0f, 2.0f)
        lineTo(6.0f, 2.0f)
        curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
        lineTo(4.0f, 20.0f)
        curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 1.99f, 2.0f)
        lineTo(18.0f, 22.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        lineTo(20.0f, 8.0f)
        lineToRelative(-6.0f, -6.0f)
        close()
        moveTo(18.0f, 20.0f)
        lineTo(6.0f, 20.0f)
        lineTo(6.0f, 4.0f)
        horizontalLineToRelative(7.0f)
        verticalLineToRelative(5.0f)
        horizontalLineToRelative(5.0f)
        verticalLineToRelative(11.0f)
        close()
        moveTo(8.0f, 15.01f)
        lineToRelative(1.41f, 1.41f)
        lineTo(11.0f, 14.84f)
        lineTo(11.0f, 19.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(-4.16f)
        lineToRelative(1.59f, 1.59f)
        lineTo(16.0f, 15.01f)
        lineTo(12.01f, 11.0f)
        close()
      }
    }
    return _uploadFile!!
  }

private var _verified: ImageVector? = null
public val Icons.Filled.Verified: ImageVector
  get() {
    _verified?.let { return it }
    _verified = materialIcon(name = "Filled.Verified") {
      materialPath {
        moveTo(23.0f, 12.0f)
        lineToRelative(-2.44f, -2.79f)
        lineToRelative(0.34f, -3.69f)
        lineToRelative(-3.61f, -0.82f)
        lineTo(15.4f, 1.5f)
        lineTo(12.0f, 2.96f)
        lineTo(8.6f, 1.5f)
        lineTo(6.71f, 4.69f)
        lineTo(3.1f, 5.5f)
        lineTo(3.44f, 9.2f)
        lineTo(1.0f, 12.0f)
        lineToRelative(2.44f, 2.79f)
        lineToRelative(-0.34f, 3.7f)
        lineToRelative(3.61f, 0.82f)
        lineTo(8.6f, 22.5f)
        lineToRelative(3.4f, -1.47f)
        lineToRelative(3.4f, 1.46f)
        lineToRelative(1.89f, -3.19f)
        lineToRelative(3.61f, -0.82f)
        lineToRelative(-0.34f, -3.69f)
        lineTo(23.0f, 12.0f)
        close()
        moveTo(10.09f, 16.72f)
        lineToRelative(-3.8f, -3.81f)
        lineToRelative(1.48f, -1.48f)
        lineToRelative(2.32f, 2.33f)
        lineToRelative(5.85f, -5.87f)
        lineToRelative(1.48f, 1.48f)
        lineTo(10.09f, 16.72f)
        close()
      }
    }
    return _verified!!
  }
