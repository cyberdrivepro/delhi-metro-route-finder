package in.surajmodi.metro;

import android.Manifest;
import android.content.pm.PackageManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;

/**
 * Grants WebView GPS and QR Camera permissions strictly for the local app origin,
 * supporting both precise (FINE) and approximate (COARSE) location on Android 12+.
 */
public class GeoClient extends WebChromeClient {
    static final int REQ_LOCATION = 1;
    static final int REQ_CAMERA = 3;
    private final MainActivity act;

    public GeoClient(MainActivity act) {
        this.act = act;
    }

    static boolean isAllowedOrigin(String origin) {
        if (origin == null) return false;
        String norm = origin.endsWith("/") ? origin : origin + "/";
        return norm.startsWith(MainActivity.APP_ORIGIN);
    }

    @Override
    public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
        if (!isAllowedOrigin(origin)) {
            cb.invoke(origin, false, false);
            return;
        }
        boolean hasFine = act.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean hasCoarse = act.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (hasFine || hasCoarse) {
            cb.invoke(origin, true, false);
        } else {
            if (act.pendingCb != null) {
                try { act.pendingCb.invoke(act.pendingOrigin, false, false); } catch (Exception ignored) {}
            }
            act.pendingCb = cb;
            act.pendingOrigin = origin;
            act.requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOCATION);
        }
    }

    @Override
    public void onPermissionRequest(PermissionRequest request) {
        if (request == null || request.getOrigin() == null ||
                !isAllowedOrigin(request.getOrigin().toString())) {
            if (request != null) request.deny();
            return;
        }
        String[] resources = request.getResources();
        boolean needsCam = false;
        for (String r : resources) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) needsCam = true;
        }
        if (!needsCam) {
            request.deny();
            return;
        }
        if (act.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
        } else {
            act.pendingCamReq = request;
            act.requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
        }
    }
}
