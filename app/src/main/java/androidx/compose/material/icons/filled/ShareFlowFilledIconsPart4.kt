package androidx.compose.material.icons.filled

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

private var _expandMore: ImageVector? = null
public val Icons.Filled.ExpandMore: ImageVector
  get() {
    _expandMore?.let { return it }
    _expandMore = materialIcon(name = "Filled.ExpandMore") {
      materialPath {
        moveTo(16.59f, 8.59f)
        lineTo(12.0f, 13.17f)
        lineTo(7.41f, 8.59f)
        lineTo(6.0f, 10.0f)
        lineToRelative(6.0f, 6.0f)
        lineToRelative(6.0f, -6.0f)
        close()
      }
    }
    return _expandMore!!
  }

private var _fingerprint: ImageVector? = null
public val Icons.Filled.Fingerprint: ImageVector
  get() {
    _fingerprint?.let { return it }
    _fingerprint = materialIcon(name = "Filled.Fingerprint") {
      materialPath {
        moveTo(17.81f, 4.47f)
        curveToRelative(-0.08f, 0.0f, -0.16f, -0.02f, -0.23f, -0.06f)
        curveTo(15.66f, 3.42f, 14.0f, 3.0f, 12.01f, 3.0f)
        curveToRelative(-1.98f, 0.0f, -3.86f, 0.47f, -5.57f, 1.41f)
        curveToRelative(-0.24f, 0.13f, -0.54f, 0.04f, -0.68f, -0.2f)
        curveToRelative(-0.13f, -0.24f, -0.04f, -0.55f, 0.2f, -0.68f)
        curveTo(7.82f, 2.52f, 9.86f, 2.0f, 12.01f, 2.0f)
        curveToRelative(2.13f, 0.0f, 3.99f, 0.47f, 6.03f, 1.52f)
        curveToRelative(0.25f, 0.13f, 0.34f, 0.43f, 0.21f, 0.67f)
        curveToRelative(-0.09f, 0.18f, -0.26f, 0.28f, -0.44f, 0.28f)
        close()
        moveTo(3.5f, 9.72f)
        curveToRelative(-0.1f, 0.0f, -0.2f, -0.03f, -0.29f, -0.09f)
        curveToRelative(-0.23f, -0.16f, -0.28f, -0.47f, -0.12f, -0.7f)
        curveToRelative(0.99f, -1.4f, 2.25f, -2.5f, 3.75f, -3.27f)
        curveTo(9.98f, 4.04f, 14.0f, 4.03f, 17.15f, 5.65f)
        curveToRelative(1.5f, 0.77f, 2.76f, 1.86f, 3.75f, 3.25f)
        curveToRelative(0.16f, 0.22f, 0.11f, 0.54f, -0.12f, 0.7f)
        curveToRelative(-0.23f, 0.16f, -0.54f, 0.11f, -0.7f, -0.12f)
        curveToRelative(-0.9f, -1.26f, -2.04f, -2.25f, -3.39f, -2.94f)
        curveToRelative(-2.87f, -1.47f, -6.54f, -1.47f, -9.4f, 0.01f)
        curveToRelative(-1.36f, 0.7f, -2.5f, 1.7f, -3.4f, 2.96f)
        curveToRelative(-0.08f, 0.14f, -0.23f, 0.21f, -0.39f, 0.21f)
        close()
        moveTo(9.75f, 21.79f)
        curveToRelative(-0.13f, 0.0f, -0.26f, -0.05f, -0.35f, -0.15f)
        curveToRelative(-0.87f, -0.87f, -1.34f, -1.43f, -2.01f, -2.64f)
        curveToRelative(-0.69f, -1.23f, -1.05f, -2.73f, -1.05f, -4.34f)
        curveToRelative(0.0f, -2.97f, 2.54f, -5.39f, 5.66f, -5.39f)
        reflectiveCurveToRelative(5.66f, 2.42f, 5.66f, 5.39f)
        curveToRelative(0.0f, 0.28f, -0.22f, 0.5f, -0.5f, 0.5f)
        reflectiveCurveToRelative(-0.5f, -0.22f, -0.5f, -0.5f)
        curveToRelative(0.0f, -2.42f, -2.09f, -4.39f, -4.66f, -4.39f)
        curveToRelative(-2.57f, 0.0f, -4.66f, 1.97f, -4.66f, 4.39f)
        curveToRelative(0.0f, 1.44f, 0.32f, 2.77f, 0.93f, 3.85f)
        curveToRelative(0.64f, 1.15f, 1.08f, 1.64f, 1.85f, 2.42f)
        curveToRelative(0.19f, 0.2f, 0.19f, 0.51f, 0.0f, 0.71f)
        curveToRelative(-0.11f, 0.1f, -0.24f, 0.15f, -0.37f, 0.15f)
        close()
        moveTo(16.92f, 19.94f)
        curveToRelative(-1.19f, 0.0f, -2.24f, -0.3f, -3.1f, -0.89f)
        curveToRelative(-1.49f, -1.01f, -2.38f, -2.65f, -2.38f, -4.39f)
        curveToRelative(0.0f, -0.28f, 0.22f, -0.5f, 0.5f, -0.5f)
        reflectiveCurveToRelative(0.5f, 0.22f, 0.5f, 0.5f)
        curveToRelative(0.0f, 1.41f, 0.72f, 2.74f, 1.94f, 3.56f)
        curveToRelative(0.71f, 0.48f, 1.54f, 0.71f, 2.54f, 0.71f)
        curveToRelative(0.24f, 0.0f, 0.64f, -0.03f, 1.04f, -0.1f)
        curveToRelative(0.27f, -0.05f, 0.53f, 0.13f, 0.58f, 0.41f)
        curveToRelative(0.05f, 0.27f, -0.13f, 0.53f, -0.41f, 0.58f)
        curveToRelative(-0.57f, 0.11f, -1.07f, 0.12f, -1.21f, 0.12f)
        close()
        moveTo(14.91f, 22.0f)
        curveToRelative(-0.04f, 0.0f, -0.09f, -0.01f, -0.13f, -0.02f)
        curveToRelative(-1.59f, -0.44f, -2.63f, -1.03f, -3.72f, -2.1f)
        curveToRelative(-1.4f, -1.39f, -2.17f, -3.24f, -2.17f, -5.22f)
        curveToRelative(0.0f, -1.62f, 1.38f, -2.94f, 3.08f, -2.94f)
        curveToRelative(1.7f, 0.0f, 3.08f, 1.32f, 3.08f, 2.94f)
        curveToRelative(0.0f, 1.07f, 0.93f, 1.94f, 2.08f, 1.94f)
        reflectiveCurveToRelative(2.08f, -0.87f, 2.08f, -1.94f)
        curveToRelative(0.0f, -3.77f, -3.25f, -6.83f, -7.25f, -6.83f)
        curveToRelative(-2.84f, 0.0f, -5.44f, 1.58f, -6.61f, 4.03f)
        curveToRelative(-0.39f, 0.81f, -0.59f, 1.76f, -0.59f, 2.8f)
        curveToRelative(0.0f, 0.78f, 0.07f, 2.01f, 0.67f, 3.61f)
        curveToRelative(0.1f, 0.26f, -0.03f, 0.55f, -0.29f, 0.64f)
        curveToRelative(-0.26f, 0.1f, -0.55f, -0.04f, -0.64f, -0.29f)
        curveToRelative(-0.49f, -1.31f, -0.73f, -2.61f, -0.73f, -3.96f)
        curveToRelative(0.0f, -1.2f, 0.23f, -2.29f, 0.68f, -3.24f)
        curveToRelative(1.33f, -2.79f, 4.28f, -4.6f, 7.51f, -4.6f)
        curveToRelative(4.55f, 0.0f, 8.25f, 3.51f, 8.25f, 7.83f)
        curveToRelative(0.0f, 1.62f, -1.38f, 2.94f, -3.08f, 2.94f)
        reflectiveCurveToRelative(-3.08f, -1.32f, -3.08f, -2.94f)
        curveToRelative(0.0f, -1.07f, -0.93f, -1.94f, -2.08f, -1.94f)
        reflectiveCurveToRelative(-2.08f, 0.87f, -2.08f, 1.94f)
        curveToRelative(0.0f, 1.71f, 0.66f, 3.31f, 1.87f, 4.51f)
        curveToRelative(0.95f, 0.94f, 1.86f, 1.46f, 3.27f, 1.85f)
        curveToRelative(0.27f, 0.07f, 0.42f, 0.35f, 0.35f, 0.61f)
        curveToRelative(-0.05f, 0.23f, -0.26f, 0.38f, -0.47f, 0.38f)
        close()
      }
    }
    return _fingerprint!!
  }

private var _flashOff: ImageVector? = null
public val Icons.Filled.FlashOff: ImageVector
  get() {
    _flashOff?.let { return it }
    _flashOff = materialIcon(name = "Filled.FlashOff") {
      materialPath {
        moveTo(3.27f, 3.0f)
        lineTo(2.0f, 4.27f)
        lineToRelative(5.0f, 5.0f)
        verticalLineTo(13.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(9.0f)
        lineToRelative(3.58f, -6.14f)
        lineTo(17.73f, 20.0f)
        lineTo(19.0f, 18.73f)
        lineTo(3.27f, 3.0f)
        close()
        moveTo(17.0f, 10.0f)
        horizontalLineToRelative(-4.0f)
        lineToRelative(4.0f, -8.0f)
        horizontalLineTo(7.0f)
        verticalLineToRelative(2.18f)
        lineToRelative(8.46f, 8.46f)
        lineTo(17.0f, 10.0f)
        close()
      }
    }
    return _flashOff!!
  }

private var _flashOn: ImageVector? = null
public val Icons.Filled.FlashOn: ImageVector
  get() {
    _flashOn?.let { return it }
    _flashOn = materialIcon(name = "Filled.FlashOn") {
      materialPath {
        moveTo(7.0f, 2.0f)
        verticalLineToRelative(11.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(9.0f)
        lineToRelative(7.0f, -12.0f)
        horizontalLineToRelative(-4.0f)
        lineToRelative(4.0f, -8.0f)
        close()
      }
    }
    return _flashOn!!
  }

private var _folder: ImageVector? = null
public val Icons.Filled.Folder: ImageVector
  get() {
    _folder?.let { return it }
    _folder = materialIcon(name = "Filled.Folder") {
      materialPath {
        moveTo(10.0f, 4.0f)
        horizontalLineTo(4.0f)
        curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
        lineTo(2.0f, 18.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(16.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineTo(8.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        horizontalLineToRelative(-8.0f)
        lineToRelative(-2.0f, -2.0f)
        close()
      }
    }
    return _folder!!
  }

private var _folderOpen: ImageVector? = null
public val Icons.Filled.FolderOpen: ImageVector
  get() {
    _folderOpen?.let { return it }
    _folderOpen = materialIcon(name = "Filled.FolderOpen") {
      materialPath {
        moveTo(20.0f, 6.0f)
        horizontalLineToRelative(-8.0f)
        lineToRelative(-2.0f, -2.0f)
        lineTo(4.0f, 4.0f)
        curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
        lineTo(2.0f, 18.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(16.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        lineTo(22.0f, 8.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(20.0f, 18.0f)
        lineTo(4.0f, 18.0f)
        lineTo(4.0f, 8.0f)
        horizontalLineToRelative(16.0f)
        verticalLineToRelative(10.0f)
        close()
      }
    }
    return _folderOpen!!
  }

private var _folderZip: ImageVector? = null
public val Icons.Filled.FolderZip: ImageVector
  get() {
    _folderZip?.let { return it }
    _folderZip = materialIcon(name = "Filled.FolderZip") {
      materialPath {
        moveTo(20.0f, 6.0f)
        horizontalLineToRelative(-8.0f)
        lineToRelative(-2.0f, -2.0f)
        horizontalLineTo(4.0f)
        curveTo(2.9f, 4.0f, 2.01f, 4.9f, 2.01f, 6.0f)
        lineTo(2.0f, 18.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(16.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineTo(8.0f)
        curveTo(22.0f, 6.9f, 21.1f, 6.0f, 20.0f, 6.0f)
        close()
        moveTo(18.0f, 12.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineTo(8.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(2.0f)
        verticalLineTo(12.0f)
        close()
      }
    }
    return _folderZip!!
  }

private var _forward10: ImageVector? = null
public val Icons.Filled.Forward10: ImageVector
  get() {
    _forward10?.let { return it }
    _forward10 = materialIcon(name = "Filled.Forward10") {
      materialPath {
        moveTo(18.0f, 13.0f)
        curveToRelative(0.0f, 3.31f, -2.69f, 6.0f, -6.0f, 6.0f)
        reflectiveCurveToRelative(-6.0f, -2.69f, -6.0f, -6.0f)
        reflectiveCurveToRelative(2.69f, -6.0f, 6.0f, -6.0f)
        verticalLineToRelative(4.0f)
        lineToRelative(5.0f, -5.0f)
        lineToRelative(-5.0f, -5.0f)
        verticalLineToRelative(4.0f)
        curveToRelative(-4.42f, 0.0f, -8.0f, 3.58f, -8.0f, 8.0f)
        curveToRelative(0.0f, 4.42f, 3.58f, 8.0f, 8.0f, 8.0f)
        reflectiveCurveToRelative(8.0f, -3.58f, 8.0f, -8.0f)
        horizontalLineTo(18.0f)
        close()
      }
      materialPath {
        moveTo(10.86f, 15.94f)
        lineToRelative(0.0f, -4.27f)
        lineToRelative(-0.09f, 0.0f)
        lineToRelative(-1.77f, 0.63f)
        lineToRelative(0.0f, 0.69f)
        lineToRelative(1.01f, -0.31f)
        lineToRelative(0.0f, 3.26f)
        close()
      }
      materialPath {
        moveTo(12.25f, 13.44f)
        verticalLineToRelative(0.74f)
        curveToRelative(0.0f, 1.9f, 1.31f, 1.82f, 1.44f, 1.82f)
        curveToRelative(0.14f, 0.0f, 1.44f, 0.09f, 1.44f, -1.82f)
        verticalLineToRelative(-0.74f)
        curveToRelative(0.0f, -1.9f, -1.31f, -1.82f, -1.44f, -1.82f)
        curveTo(13.55f, 11.62f, 12.25f, 11.53f, 12.25f, 13.44f)
        close()
        moveTo(14.29f, 13.32f)
        verticalLineToRelative(0.97f)
        curveToRelative(0.0f, 0.77f, -0.21f, 1.03f, -0.59f, 1.03f)
        curveToRelative(-0.38f, 0.0f, -0.6f, -0.26f, -0.6f, -1.03f)
        verticalLineToRelative(-0.97f)
        curveToRelative(0.0f, -0.75f, 0.22f, -1.01f, 0.59f, -1.01f)
        curveTo(14.07f, 12.3f, 14.29f, 12.57f, 14.29f, 13.32f)
        close()
      }
    }
    return _forward10!!
  }

private var _fullscreen: ImageVector? = null
public val Icons.Filled.Fullscreen: ImageVector
  get() {
    _fullscreen?.let { return it }
    _fullscreen = materialIcon(name = "Filled.Fullscreen") {
      materialPath {
        moveTo(7.0f, 14.0f)
        lineTo(5.0f, 14.0f)
        verticalLineToRelative(5.0f)
        horizontalLineToRelative(5.0f)
        verticalLineToRelative(-2.0f)
        lineTo(7.0f, 17.0f)
        verticalLineToRelative(-3.0f)
        close()
        moveTo(5.0f, 10.0f)
        horizontalLineToRelative(2.0f)
        lineTo(7.0f, 7.0f)
        horizontalLineToRelative(3.0f)
        lineTo(10.0f, 5.0f)
        lineTo(5.0f, 5.0f)
        verticalLineToRelative(5.0f)
        close()
        moveTo(17.0f, 17.0f)
        horizontalLineToRelative(-3.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(5.0f)
        verticalLineToRelative(-5.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(3.0f)
        close()
        moveTo(14.0f, 5.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(3.0f)
        horizontalLineToRelative(2.0f)
        lineTo(19.0f, 5.0f)
        horizontalLineToRelative(-5.0f)
        close()
      }
    }
    return _fullscreen!!
  }

private var _fullscreenExit: ImageVector? = null
public val Icons.Filled.FullscreenExit: ImageVector
  get() {
    _fullscreenExit?.let { return it }
    _fullscreenExit = materialIcon(name = "Filled.FullscreenExit") {
      materialPath {
        moveTo(5.0f, 16.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(3.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(-5.0f)
        lineTo(5.0f, 14.0f)
        verticalLineToRelative(2.0f)
        close()
        moveTo(8.0f, 8.0f)
        lineTo(5.0f, 8.0f)
        verticalLineToRelative(2.0f)
        horizontalLineToRelative(5.0f)
        lineTo(10.0f, 5.0f)
        lineTo(8.0f, 5.0f)
        verticalLineToRelative(3.0f)
        close()
        moveTo(14.0f, 19.0f)
        horizontalLineToRelative(2.0f)
        verticalLineToRelative(-3.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(-2.0f)
        horizontalLineToRelative(-5.0f)
        verticalLineToRelative(5.0f)
        close()
        moveTo(16.0f, 8.0f)
        lineTo(16.0f, 5.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineToRelative(5.0f)
        horizontalLineToRelative(5.0f)
        lineTo(19.0f, 8.0f)
        horizontalLineToRelative(-3.0f)
        close()
      }
    }
    return _fullscreenExit!!
  }
