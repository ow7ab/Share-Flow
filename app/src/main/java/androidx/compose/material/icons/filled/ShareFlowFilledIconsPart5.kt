package androidx.compose.material.icons.filled

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector

private var _gridView: ImageVector? = null
public val Icons.Filled.GridView: ImageVector
  get() {
    _gridView?.let { return it }
    _gridView = materialIcon(name = "Filled.GridView") {
      materialPath(pathFillType = PathFillType.EvenOdd) {
        moveTo(3.0f, 3.0f)
        verticalLineToRelative(8.0f)
        horizontalLineToRelative(8.0f)
        lineTo(11.0f, 3.0f)
        lineTo(3.0f, 3.0f)
        close()
        moveTo(9.0f, 9.0f)
        lineTo(5.0f, 9.0f)
        lineTo(5.0f, 5.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(4.0f)
        close()
        moveTo(3.0f, 13.0f)
        verticalLineToRelative(8.0f)
        horizontalLineToRelative(8.0f)
        verticalLineToRelative(-8.0f)
        lineTo(3.0f, 13.0f)
        close()
        moveTo(9.0f, 19.0f)
        lineTo(5.0f, 19.0f)
        verticalLineToRelative(-4.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(4.0f)
        close()
        moveTo(13.0f, 3.0f)
        verticalLineToRelative(8.0f)
        horizontalLineToRelative(8.0f)
        lineTo(21.0f, 3.0f)
        horizontalLineToRelative(-8.0f)
        close()
        moveTo(19.0f, 9.0f)
        horizontalLineToRelative(-4.0f)
        lineTo(15.0f, 5.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(4.0f)
        close()
        moveTo(13.0f, 13.0f)
        verticalLineToRelative(8.0f)
        horizontalLineToRelative(8.0f)
        verticalLineToRelative(-8.0f)
        horizontalLineToRelative(-8.0f)
        close()
        moveTo(19.0f, 19.0f)
        horizontalLineToRelative(-4.0f)
        verticalLineToRelative(-4.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(4.0f)
        close()
      }
    }
    return _gridView!!
  }

private var _history: ImageVector? = null
public val Icons.Filled.History: ImageVector
  get() {
    _history?.let { return it }
    _history = materialIcon(name = "Filled.History") {
      materialPath {
        moveTo(13.0f, 3.0f)
        curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
        lineTo(1.0f, 12.0f)
        lineToRelative(3.89f, 3.89f)
        lineToRelative(0.07f, 0.14f)
        lineTo(9.0f, 12.0f)
        lineTo(6.0f, 12.0f)
        curveToRelative(0.0f, -3.87f, 3.13f, -7.0f, 7.0f, -7.0f)
        reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
        reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
        curveToRelative(-1.93f, 0.0f, -3.68f, -0.79f, -4.94f, -2.06f)
        lineToRelative(-1.42f, 1.42f)
        curveTo(8.27f, 19.99f, 10.51f, 21.0f, 13.0f, 21.0f)
        curveToRelative(4.97f, 0.0f, 9.0f, -4.03f, 9.0f, -9.0f)
        reflectiveCurveToRelative(-4.03f, -9.0f, -9.0f, -9.0f)
        close()
        moveTo(12.0f, 8.0f)
        verticalLineToRelative(5.0f)
        lineToRelative(4.28f, 2.54f)
        lineToRelative(0.72f, -1.21f)
        lineToRelative(-3.5f, -2.08f)
        lineTo(13.5f, 8.0f)
        lineTo(12.0f, 8.0f)
        close()
      }
    }
    return _history!!
  }

private var _image: ImageVector? = null
public val Icons.Filled.Image: ImageVector
  get() {
    _image?.let { return it }
    _image = materialIcon(name = "Filled.Image") {
      materialPath {
        moveTo(21.0f, 19.0f)
        verticalLineTo(5.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        horizontalLineTo(5.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(14.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(14.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        close()
        moveTo(8.5f, 13.5f)
        lineToRelative(2.5f, 3.01f)
        lineTo(14.5f, 12.0f)
        lineToRelative(4.5f, 6.0f)
        horizontalLineTo(5.0f)
        lineToRelative(3.5f, -4.5f)
        close()
      }
    }
    return _image!!
  }

private var _installMobile: ImageVector? = null
public val Icons.Filled.InstallMobile: ImageVector
  get() {
    _installMobile?.let { return it }
    _installMobile = materialIcon(name = "Filled.InstallMobile") {
      materialPath {
        moveTo(17.0f, 18.0f)
        horizontalLineTo(7.0f)
        verticalLineTo(6.0f)
        horizontalLineToRelative(7.0f)
        verticalLineTo(1.0f)
        horizontalLineTo(7.0f)
        curveTo(5.9f, 1.0f, 5.0f, 1.9f, 5.0f, 3.0f)
        verticalLineToRelative(18.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(10.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        verticalLineToRelative(-5.0f)
        horizontalLineToRelative(-2.0f)
        verticalLineTo(18.0f)
        close()
      }
      materialPath {
        moveTo(18.0f, 14.0f)
        lineToRelative(5.0f, -5.0f)
        lineToRelative(-1.41f, -1.41f)
        lineToRelative(-2.59f, 2.58f)
        lineToRelative(0.0f, -7.17f)
        lineToRelative(-2.0f, 0.0f)
        lineToRelative(0.0f, 7.17f)
        lineToRelative(-2.59f, -2.58f)
        lineToRelative(-1.41f, 1.41f)
        close()
      }
    }
    return _installMobile!!
  }

private var _key: ImageVector? = null
public val Icons.Filled.Key: ImageVector
  get() {
    _key?.let { return it }
    _key = materialIcon(name = "Filled.Key") {
      materialPath {
        moveTo(21.0f, 10.0f)
        horizontalLineToRelative(-8.35f)
        curveTo(11.83f, 7.67f, 9.61f, 6.0f, 7.0f, 6.0f)
        curveToRelative(-3.31f, 0.0f, -6.0f, 2.69f, -6.0f, 6.0f)
        reflectiveCurveToRelative(2.69f, 6.0f, 6.0f, 6.0f)
        curveToRelative(2.61f, 0.0f, 4.83f, -1.67f, 5.65f, -4.0f)
        horizontalLineTo(13.0f)
        lineToRelative(2.0f, 2.0f)
        lineToRelative(2.0f, -2.0f)
        lineToRelative(2.0f, 2.0f)
        lineToRelative(4.0f, -4.04f)
        lineTo(21.0f, 10.0f)
        close()
        moveTo(7.0f, 15.0f)
        curveToRelative(-1.65f, 0.0f, -3.0f, -1.35f, -3.0f, -3.0f)
        curveToRelative(0.0f, -1.65f, 1.35f, -3.0f, 3.0f, -3.0f)
        reflectiveCurveToRelative(3.0f, 1.35f, 3.0f, 3.0f)
        curveTo(10.0f, 13.65f, 8.65f, 15.0f, 7.0f, 15.0f)
        close()
      }
    }
    return _key!!
  }

private var _language: ImageVector? = null
public val Icons.Filled.Language: ImageVector
  get() {
    _language?.let { return it }
    _language = materialIcon(name = "Filled.Language") {
      materialPath {
        moveTo(11.99f, 2.0f)
        curveTo(6.47f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
        reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
        curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
        reflectiveCurveTo(17.52f, 2.0f, 11.99f, 2.0f)
        close()
        moveTo(18.92f, 8.0f)
        horizontalLineToRelative(-2.95f)
        curveToRelative(-0.32f, -1.25f, -0.78f, -2.45f, -1.38f, -3.56f)
        curveToRelative(1.84f, 0.63f, 3.37f, 1.91f, 4.33f, 3.56f)
        close()
        moveTo(12.0f, 4.04f)
        curveToRelative(0.83f, 1.2f, 1.48f, 2.53f, 1.91f, 3.96f)
        horizontalLineToRelative(-3.82f)
        curveToRelative(0.43f, -1.43f, 1.08f, -2.76f, 1.91f, -3.96f)
        close()
        moveTo(4.26f, 14.0f)
        curveTo(4.1f, 13.36f, 4.0f, 12.69f, 4.0f, 12.0f)
        reflectiveCurveToRelative(0.1f, -1.36f, 0.26f, -2.0f)
        horizontalLineToRelative(3.38f)
        curveToRelative(-0.08f, 0.66f, -0.14f, 1.32f, -0.14f, 2.0f)
        curveToRelative(0.0f, 0.68f, 0.06f, 1.34f, 0.14f, 2.0f)
        lineTo(4.26f, 14.0f)
        close()
        moveTo(5.08f, 16.0f)
        horizontalLineToRelative(2.95f)
        curveToRelative(0.32f, 1.25f, 0.78f, 2.45f, 1.38f, 3.56f)
        curveToRelative(-1.84f, -0.63f, -3.37f, -1.9f, -4.33f, -3.56f)
        close()
        moveTo(8.03f, 8.0f)
        lineTo(5.08f, 8.0f)
        curveToRelative(0.96f, -1.66f, 2.49f, -2.93f, 4.33f, -3.56f)
        curveTo(8.81f, 5.55f, 8.35f, 6.75f, 8.03f, 8.0f)
        close()
        moveTo(12.0f, 19.96f)
        curveToRelative(-0.83f, -1.2f, -1.48f, -2.53f, -1.91f, -3.96f)
        horizontalLineToRelative(3.82f)
        curveToRelative(-0.43f, 1.43f, -1.08f, 2.76f, -1.91f, 3.96f)
        close()
        moveTo(14.34f, 14.0f)
        lineTo(9.66f, 14.0f)
        curveToRelative(-0.09f, -0.66f, -0.16f, -1.32f, -0.16f, -2.0f)
        curveToRelative(0.0f, -0.68f, 0.07f, -1.35f, 0.16f, -2.0f)
        horizontalLineToRelative(4.68f)
        curveToRelative(0.09f, 0.65f, 0.16f, 1.32f, 0.16f, 2.0f)
        curveToRelative(0.0f, 0.68f, -0.07f, 1.34f, -0.16f, 2.0f)
        close()
        moveTo(14.59f, 19.56f)
        curveToRelative(0.6f, -1.11f, 1.06f, -2.31f, 1.38f, -3.56f)
        horizontalLineToRelative(2.95f)
        curveToRelative(-0.96f, 1.65f, -2.49f, 2.93f, -4.33f, 3.56f)
        close()
        moveTo(16.36f, 14.0f)
        curveToRelative(0.08f, -0.66f, 0.14f, -1.32f, 0.14f, -2.0f)
        curveToRelative(0.0f, -0.68f, -0.06f, -1.34f, -0.14f, -2.0f)
        horizontalLineToRelative(3.38f)
        curveToRelative(0.16f, 0.64f, 0.26f, 1.31f, 0.26f, 2.0f)
        reflectiveCurveToRelative(-0.1f, 1.36f, -0.26f, 2.0f)
        horizontalLineToRelative(-3.38f)
        close()
      }
    }
    return _language!!
  }

private var _libraryMusic: ImageVector? = null
public val Icons.Filled.LibraryMusic: ImageVector
  get() {
    _libraryMusic?.let { return it }
    _libraryMusic = materialIcon(name = "Filled.LibraryMusic") {
      materialPath {
        moveTo(20.0f, 2.0f)
        lineTo(8.0f, 2.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(12.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(12.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        lineTo(22.0f, 4.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(18.0f, 7.0f)
        horizontalLineToRelative(-3.0f)
        verticalLineToRelative(5.5f)
        curveToRelative(0.0f, 1.38f, -1.12f, 2.5f, -2.5f, 2.5f)
        reflectiveCurveTo(10.0f, 13.88f, 10.0f, 12.5f)
        reflectiveCurveToRelative(1.12f, -2.5f, 2.5f, -2.5f)
        curveToRelative(0.57f, 0.0f, 1.08f, 0.19f, 1.5f, 0.51f)
        lineTo(14.0f, 5.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(2.0f)
        close()
        moveTo(4.0f, 6.0f)
        lineTo(2.0f, 6.0f)
        verticalLineToRelative(14.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(14.0f)
        verticalLineToRelative(-2.0f)
        lineTo(4.0f, 20.0f)
        lineTo(4.0f, 6.0f)
        close()
      }
    }
    return _libraryMusic!!
  }

private var _link: ImageVector? = null
public val Icons.Filled.Link: ImageVector
  get() {
    _link?.let { return it }
    _link = materialIcon(name = "Filled.Link") {
      materialPath {
        moveTo(3.9f, 12.0f)
        curveToRelative(0.0f, -1.71f, 1.39f, -3.1f, 3.1f, -3.1f)
        horizontalLineToRelative(4.0f)
        lineTo(11.0f, 7.0f)
        lineTo(7.0f, 7.0f)
        curveToRelative(-2.76f, 0.0f, -5.0f, 2.24f, -5.0f, 5.0f)
        reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(-1.9f)
        lineTo(7.0f, 15.1f)
        curveToRelative(-1.71f, 0.0f, -3.1f, -1.39f, -3.1f, -3.1f)
        close()
        moveTo(8.0f, 13.0f)
        horizontalLineToRelative(8.0f)
        verticalLineToRelative(-2.0f)
        lineTo(8.0f, 11.0f)
        verticalLineToRelative(2.0f)
        close()
        moveTo(17.0f, 7.0f)
        horizontalLineToRelative(-4.0f)
        verticalLineToRelative(1.9f)
        horizontalLineToRelative(4.0f)
        curveToRelative(1.71f, 0.0f, 3.1f, 1.39f, 3.1f, 3.1f)
        reflectiveCurveToRelative(-1.39f, 3.1f, -3.1f, 3.1f)
        horizontalLineToRelative(-4.0f)
        lineTo(13.0f, 17.0f)
        horizontalLineToRelative(4.0f)
        curveToRelative(2.76f, 0.0f, 5.0f, -2.24f, 5.0f, -5.0f)
        reflectiveCurveToRelative(-2.24f, -5.0f, -5.0f, -5.0f)
        close()
      }
    }
    return _link!!
  }

private var _lockOpen: ImageVector? = null
public val Icons.Filled.LockOpen: ImageVector
  get() {
    _lockOpen?.let { return it }
    _lockOpen = materialIcon(name = "Filled.LockOpen") {
      materialPath {
        moveTo(12.0f, 17.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
        reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
        reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
        close()
        moveTo(18.0f, 8.0f)
        horizontalLineToRelative(-1.0f)
        lineTo(17.0f, 6.0f)
        curveToRelative(0.0f, -2.76f, -2.24f, -5.0f, -5.0f, -5.0f)
        reflectiveCurveTo(7.0f, 3.24f, 7.0f, 6.0f)
        horizontalLineToRelative(1.9f)
        curveToRelative(0.0f, -1.71f, 1.39f, -3.1f, 3.1f, -3.1f)
        curveToRelative(1.71f, 0.0f, 3.1f, 1.39f, 3.1f, 3.1f)
        verticalLineToRelative(2.0f)
        lineTo(6.0f, 8.0f)
        curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
        verticalLineToRelative(10.0f)
        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
        horizontalLineToRelative(12.0f)
        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
        lineTo(20.0f, 10.0f)
        curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(18.0f, 20.0f)
        lineTo(6.0f, 20.0f)
        lineTo(6.0f, 10.0f)
        horizontalLineToRelative(12.0f)
        verticalLineToRelative(10.0f)
        close()
      }
    }
    return _lockOpen!!
  }

private var _musicNote: ImageVector? = null
public val Icons.Filled.MusicNote: ImageVector
  get() {
    _musicNote?.let { return it }
    _musicNote = materialIcon(name = "Filled.MusicNote") {
      materialPath {
        moveTo(12.0f, 3.0f)
        verticalLineToRelative(10.55f)
        curveToRelative(-0.59f, -0.34f, -1.27f, -0.55f, -2.0f, -0.55f)
        curveToRelative(-2.21f, 0.0f, -4.0f, 1.79f, -4.0f, 4.0f)
        reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
        reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
        verticalLineTo(7.0f)
        horizontalLineToRelative(4.0f)
        verticalLineTo(3.0f)
        horizontalLineToRelative(-6.0f)
        close()
      }
    }
    return _musicNote!!
  }
