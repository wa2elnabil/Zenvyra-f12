package com.zenvyra.app.service;

import com.zenvyra.app.service.IVpnStateListener;

interface IVpnService {
    String getStatus();
    void registerListener(IVpnStateListener listener);
    void unregisterListener(IVpnStateListener listener);
}
