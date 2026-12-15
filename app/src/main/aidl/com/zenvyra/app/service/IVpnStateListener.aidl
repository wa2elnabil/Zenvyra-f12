package com.zenvyra.app.service;

oneway interface IVpnStateListener {
    void onStateChanged(String statusJson);
}
