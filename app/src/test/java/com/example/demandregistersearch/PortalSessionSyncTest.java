package com.example.demandregistersearch;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PortalSessionSyncTest {
    @Test
    public void hubInitialUrlFollowsSyncedPrimarySession() {
        assertEquals(PortalSession.START_URL, PortalSession.resolveInitialHubUrl(false));
        assertEquals(PortalSession.HOME_URL, PortalSession.resolveInitialHubUrl(true));
    }

    @Test
    public void jalasiriInitialUrlFollowsPrimaryAndGpmSync() {
        assertEquals(PortalSession.START_URL, PortalSession.resolveInitialJalasiriUrl(false, false));
        assertEquals(PortalSession.HOME_URL, PortalSession.resolveInitialJalasiriUrl(true, false));
        assertEquals(PortalSession.JALASIRI_PROGRESS_URL, PortalSession.resolveInitialJalasiriUrl(true, true));
    }

    @Test
    public void detectsServerRedirectToLogin() {
        assertTrue(PortalSession.isRedirectToLogin(302, "https://epanchayat.telangana.gov.in/cs"));
        assertTrue(PortalSession.isRedirectToLogin(302, "/login"));
        assertTrue(PortalSession.isRedirectToLogin(302, "/logout"));
        assertTrue(PortalSession.isRedirectToLogin(302, "https://epanchayat.telangana.gov.in/"));
        assertFalse(PortalSession.isRedirectToLogin(302, "https://epanchayat.telangana.gov.in/ihome"));
        assertFalse(PortalSession.isRedirectToLogin(200, "https://epanchayat.telangana.gov.in/cs"));
    }

    @Test
    public void distinguishesAuthenticatedHubFromLoginPage() {
        assertTrue(PortalSession.looksLikeUnauthenticatedHome("<div>Department Login <input id='npwd' /></div>"));
        assertFalse(PortalSession.looksLikeUnauthenticatedHome("<form><input value='GP Monitoring New'></form>"));
        assertFalse(PortalSession.looksLikeUnauthenticatedHome("<html><body>Loading...</body></html>"));
    }
}
