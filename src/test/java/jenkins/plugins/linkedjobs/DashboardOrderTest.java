package jenkins.plugins.linkedjobs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import hudson.model.FreeStyleProject;
import java.util.List;
import jenkins.plugins.linkedjobs.settings.GlobalSettings;
import org.htmlunit.html.HtmlAnchor;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class DashboardOrderTest {
    @Test
    void sortsOrphansByFullDisplayName(JenkinsRule j) throws Exception {
        var missing = j.jenkins.getLabelAtom("no-such-agent");
        GlobalSettings.get().setDashboardOrphanedJobsDetailedView(false);

        var b = j.createFolder("teamB").createProject(FreeStyleProject.class, "alpha");
        var a = j.createFolder("teamA").createProject(FreeStyleProject.class, "zulu");
        b.setAssignedLabel(missing);
        a.setAssignedLabel(missing);

        try (var client = j.createWebClient()) {
            client.getOptions().setJavaScriptEnabled(false);
            HtmlPage page = client.goTo("labelsdashboard/");
            var links = page.<HtmlAnchor>getByXPath("//table[@id='llj-orphaned-jobs']//a[contains(@href, '/job/')]");
            assertEquals(
                    List.of(a.getAbsoluteUrl(), b.getAbsoluteUrl()),
                    links.stream().map(HtmlAnchor::getHrefAttribute).toList());
        }
    }
}
