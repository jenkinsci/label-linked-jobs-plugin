package jenkins.plugins.linkedjobs.helpers;

import org.kohsuke.stapler.Stapler;

/** Request-scoped preference for displaying enabled jobs only. */
public final class JobDisplayFilter {

    private JobDisplayFilter() {}

    public static boolean enabledOnly() {
        var request = Stapler.getCurrentRequest2();
        return request != null && Boolean.parseBoolean(request.getParameter("enabledOnly"));
    }
}
