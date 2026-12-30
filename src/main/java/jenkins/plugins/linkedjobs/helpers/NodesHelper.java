package jenkins.plugins.linkedjobs.helpers;

import edu.umd.cs.findbugs.annotations.CheckForNull;
import hudson.model.AbstractProject;
import hudson.model.Label;
import hudson.model.Node;
import hudson.slaves.Cloud;
import java.util.ArrayList;
import java.util.List;
import jenkins.model.Jenkins;
import org.kohsuke.accmod.Restricted;
import org.kohsuke.accmod.restrictions.NoExternalUse;

/**
 * Tells which nodes, including the built-in one, can run jobs.
 */
@Restricted(NoExternalUse.class)
public final class NodesHelper {

    private NodesHelper() {}

    /**
     * @return all nodes that have at least one executor, as the others never run any job
     */
    public static List<Node> getNodesWithExecutors() {
        Jenkins jenkins = Jenkins.get();
        List<Node> result = new ArrayList<>();
        // do not forget the built-in node, which is not part of getNodes()
        result.add(jenkins);
        result.addAll(jenkins.getNodes());
        result.removeIf(node -> node.getNumExecutors() < 1);
        return result;
    }

    /**
     * @param label the label of a job, null for a job without a label
     * @return the nodes that can run jobs with this label
     */
    public static List<Node> getNodesFor(@CheckForNull Label label) {
        List<Node> result = getNodesWithExecutors();
        result.removeIf(node -> label == null ? node.getMode() == Node.Mode.EXCLUSIVE : !label.matches(node));
        return result;
    }

    /** @return the number of configured nodes that can run the job */
    public static int getMatchingNodeCount(AbstractProject<?, ?> job) {
        return getNodesFor(job.getAssignedLabel()).size();
    }

    /**
     * @param label the label of a job, or null for a job without a label
     * @return whether a cloud can provision a node for the label
     */
    public static boolean canProvision(@CheckForNull Label label) {
        return Jenkins.get().clouds.stream().anyMatch(cloud -> cloud.canProvision(new Cloud.CloudState(label, 0)));
    }
}
