package com.insightzz.alertService.whatsapp.api;

/**
 * Implemented by the backend; called by the whatsapp module once per new button press
 * (CONTRACTS 6). The backend calls AlertService.action(...) exactly as for Zotoc (3.2).
 */
public interface ButtonActionListener {

    void onButtonAction(ButtonAction a);
}
