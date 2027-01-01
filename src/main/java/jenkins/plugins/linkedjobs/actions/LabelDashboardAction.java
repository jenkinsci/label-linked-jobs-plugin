/*
 * The MIT License
 *
 * Copyright (C) 2014 Dominique Brice
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is furnished
 * to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package jenkins.plugins.linkedjobs.actions;

import hudson.Extension;
import hudson.model.AbstractProject;
import hudson.model.Api;
import hudson.model.Label;
import hudson.model.Node;
import hudson.model.RootAction;
import hudson.model.TopLevelItem;
import hudson.model.labels.LabelAtom;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jenkins.model.Jenkins;
import jenkins.plugins.linkedjobs.Messages;
import jenkins.plugins.linkedjobs.helpers.JobDisplayFilter;
import jenkins.plugins.linkedjobs.helpers.NodesHelper;
import jenkins.plugins.linkedjobs.helpers.TriggeredJobsHelper;
import jenkins.plugins.linkedjobs.model.LabelAtomData;
import jenkins.plugins.linkedjobs.model.NodeData;
import jenkins.plugins.linkedjobs.model.TriggeredJob;
import jenkins.plugins.linkedjobs.settings.GlobalSettings;
import org.kohsuke.stapler.Stapler;
import org.kohsuke.stapler.StaplerRequest2;
import org.kohsuke.stapler.export.Exported;
import org.kohsuke.stapler.export.ExportedBean;

/**
 * Action (and ExtensionPoint!) responsible for the display of the Labels Dashboard plugin page.
 * Scans all jobs and nodes of this jenkins instance to extract all used (and unused) labels
 * @author dominiquebrice
 */
@Extension
public class LabelDashboardAction implements RootAction {

    private static final String DASHBOARD_DATA = LabelDashboardAction.class.getName() + ".data";

    static final class JobData {
        final List<AbstractProject> jobs;
        final HashMap<Label, HashMap<AbstractProject<?, ?>, TriggeredJob>> triggered = new HashMap<>();
        final HashMap<Label, List<AbstractProject<?, ?>>> defaults = new HashMap<>();
        final Map<Label, List<Node>> matches = new HashMap<>();
        final Map<Label, Integer> cloudCounts = new HashMap<>();

        JobData(List<AbstractProject> jobs) {
            this.jobs = jobs;
            TriggeredJobsHelper.populateTriggeredJobs(triggered, jobs);
            TriggeredJobsHelper.populateJobsWithLabelDefaultValue(defaults, jobs);
        }

        List<Node> nodesFor(Label label) {
            return matches.computeIfAbsent(label, NodesHelper::getNodesFor);
        }

        int cloudCount(Label label) {
            return cloudCounts.computeIfAbsent(label, LabelAtomData::countClouds);
        }

        LabelAtomData atomData(LabelAtom atom) {
            return new LabelAtomData(atom, cloudCount(atom));
        }
    }

    public String getIconFileName() {
        return "symbol-pricetags-outline plugin-ionicons-api";
    }

    public String getDisplayName() {
        return Messages.LabelDashboardAction_DisplayName();
    }

    public String getUrlName() {
        return "labelsdashboard";
    }

    public boolean getEnabledOnly() {
        return JobDisplayFilter.enabledOnly();
    }

    public boolean getDashboardOrphanedJobsDetailedView() {
        return GlobalSettings.get().getDashboardOrphanedJobsDetailedView();
    }

    public boolean getShowSingleNodeJobs() {
        return GlobalSettings.get().getShowSingleNodeJobs();
    }

    public boolean getShowLabellessJobs() {
        return GlobalSettings.get().getShowLabellessJobs();
    }

    /** Used by the shared jobs table to display the number of eligible agents. */
    public int getMatchingNodeCount(AbstractProject<?, ?> job) {
        var request = Stapler.getCurrentRequest2();
        if (request == null) {
            return NodesHelper.getMatchingNodeCount(job);
        }
        return jobData(request).nodesFor(job.getAssignedLabel()).size();
    }

    // Cache the scan on the request, since this root action is shared by all users.
    public boolean getRefresh() {
        var request = Stapler.getCurrentRequest2();
        if (request != null) {
            jobData(request);
        }
        return true;
    }

    private JobData jobData() {
        return jobData(Stapler.getCurrentRequest2());
    }

    JobData jobData(StaplerRequest2 request) {
        if (request == null) {
            return scanJobs();
        }
        if (request.getAttribute(DASHBOARD_DATA) instanceof JobData data) {
            return data;
        }
        JobData data = scanJobs();
        request.setAttribute(DASHBOARD_DATA, data);
        return data;
    }

    private JobData scanJobs() {
        return new JobData(collectJobs());
    }

    List<AbstractProject> collectJobs() {
        return Jenkins.get().getAllItems(AbstractProject.class);
    }

    // boolean indicator used on the dashboard page to determine whether
    // clouds information should be displayed at all
    public boolean getHasAtLeastOneCloud() {
        return Jenkins.get().clouds.size() > 0;
    }

    @ExportedBean
    public static class Data {
        private final List<LabelAtomData> labels;
        private final Collection<NodeData> nodes;

        private Data(List<LabelAtomData> labels, Collection<NodeData> nodes) {
            this.labels = labels;
            this.nodes = nodes;
        }

        @Exported(visibility = 1)
        public List<LabelAtomData> getLabels() {
            return labels;
        }

        @Exported(visibility = 1)
        public Collection<NodeData> getNodes() {
            return nodes;
        }
    }

    public final Api getApi() {
        Jenkins.get().checkPermission(Jenkins.READ);
        getRefresh();
        List<LabelAtomData> labels = getLabelsData();
        Collection<NodeData> nodes = getNodesData();
        return new Api(new Data(labels, nodes));
    }

    /**
     * This function scans all jobs and all nodes of this Jenkins instance
     * to extract all LabelAtom defined. Goal is to list, per LabelAtom, all jobs
     * and all nodes associated to it.
     * It ignores nodes' self labels, that are managed by getNodesData()
     * @return a list of LabelAtomData
     */
    public List<LabelAtomData> getLabelsData() {
        JobData data = jobData();
        HashMap<LabelAtom, LabelAtomData> tmpResult = new HashMap<LabelAtom, LabelAtomData>();

        // build a list of all the nodes self labels
        HashSet<LabelAtom> nodesSelfLabels = new HashSet<LabelAtom>();
        nodesSelfLabels.add(Jenkins.get().getSelfLabel());
        for (Node node : Jenkins.get().getNodes()) {
            nodesSelfLabels.add(node.getSelfLabel());
        }

        // Keep configured labels even when no enabled job uses them.
        listNodeLabels(data, nodesSelfLabels, tmpResult, Jenkins.get());
        for (Node node : Jenkins.get().getNodes()) {
            listNodeLabels(data, nodesSelfLabels, tmpResult, node);
        }
        listCloudTemplateLabels(data, nodesSelfLabels, tmpResult);
        Set<LabelAtom> configuredLabels = new HashSet<>(tmpResult.keySet());

        // This loop is directly inspired from hudson.model.Label.getTiedJobs()
        // List all LabelAtom used by all jobs, except nodes self labels that are
        // processed in getNodesData()
        for (AbstractProject<?, ?> job : data.jobs) {
            if (!(job instanceof TopLevelItem)) {
                continue;
            }
            Label assignedLabel = job.getAssignedLabel();
            if (assignedLabel == null) {
                // should we do something particular for jobs with no labels?
                continue;
            }

            for (LabelAtom labelAtom : assignedLabel.listAtoms()) {
                if (nodesSelfLabels.contains(labelAtom)) {
                    // skip label that corresponds to a node name
                    // see getNodesData()
                    continue;
                }
                if (!tmpResult.containsKey(labelAtom)) {
                    tmpResult.put(labelAtom, data.atomData(labelAtom));
                }
                tmpResult.get(labelAtom).addJob(job);
            }
        }

        // then browse list of triggered jobs
        for (Map.Entry<Label, HashMap<AbstractProject<?, ?>, TriggeredJob>> entry : data.triggered.entrySet()) {
            for (LabelAtom labelAtom : entry.getKey().listAtoms()) {
                if (nodesSelfLabels.contains(labelAtom)) {
                    // skip label that corresponds to a node name
                    // see getNodesData()
                    continue;
                }
                if (!tmpResult.containsKey(labelAtom)) {
                    tmpResult.put(labelAtom, data.atomData(labelAtom));
                }
                tmpResult.get(labelAtom).addTriggeredJobs(entry.getValue().values());
            }
        }

        // then browse list of jobs with default values for a Label parameter
        for (Map.Entry<Label, List<AbstractProject<?, ?>>> entry : data.defaults.entrySet()) {
            for (LabelAtom labelAtom : entry.getKey().listAtoms()) {
                if (nodesSelfLabels.contains(labelAtom)) {
                    // skip label that corresponds to a node name
                    // see getNodesData()
                    continue;
                }
                if (!tmpResult.containsKey(labelAtom)) {
                    tmpResult.put(labelAtom, data.atomData(labelAtom));
                }
                tmpResult.get(labelAtom).addJobsWithDefaultValue(entry.getValue());
            }
        }

        if (getEnabledOnly()) {
            tmpResult.values().forEach(LabelAtomData::removeDisabledJobs);
            tmpResult.values().forEach(LabelAtomData::removeDisabledTriggerSources);
            tmpResult
                    .entrySet()
                    .removeIf(entry -> entry.getValue().isEmpty() && !configuredLabels.contains(entry.getKey()));
        }
        ArrayList<LabelAtomData> result = new ArrayList<LabelAtomData>(tmpResult.values());
        // sort labels alphabetically by name
        Collections.sort(result);
        return result;
    }

    /**
     * JENKINS-25188 - Orphaned jobs do not show jobs without label when all nodes set to Label restrictions
     * This function scans all nodes to determine if at least one is in non-exclusive mode,
     * meaning it can be used to run jobs with no labels.
     * If there is no such node, jobs without labels can't be run at all
     * Nodes without executors are ignored, as they never run any job.
     * @return true only if all nodes are set to Mode.EXCLUSIVE
     */
    public static boolean getOnlyExclusiveNodes() {
        return !NodesHelper.getNodesWithExecutors().isEmpty()
                && NodesHelper.getNodesFor(null).isEmpty();
    }

    // JENKINS-25163 - Add list of jobs that do not have a label
    // this function returns all jobs that have no associated label(s)
    public List<AbstractProject<?, ?>> getJobsWithNoLabels() {
        JobData data = jobData();
        ArrayList<AbstractProject<?, ?>> noLabelsJobs = new ArrayList<AbstractProject<?, ?>>();
        for (AbstractProject<?, ?> job : data.jobs) {
            if (!(job instanceof TopLevelItem)) {
                // consider only TopLevelItem - not 100% sure why, though...
                continue;
            }
            Label jobLabel = job.getAssignedLabel();
            if (jobLabel == null && (!getEnabledOnly() || !job.isDisabled())) {
                noLabelsJobs.add(job);
            }
        }
        // sort list by jobs' full display names
        noLabelsJobs.sort(Comparator.comparing(AbstractProject::getFullDisplayName));
        return noLabelsJobs;
    }

    /**
     * @param label the label to test
     * @return true if no node can accept this label. This means that if a job has this label
     * it will remain stuck in the queue as no node can run it
     */
    private boolean isOrphanedLabel(JobData data, Label label) {
        // for jobs without a label, this looks for a node that is not in exclusive mode
        // JENKINS-25188 - Orphaned jobs do not show jobs without label when all nodes set to Label restrictions
        if (!data.nodesFor(label).isEmpty()) {
            return false;
        }

        // JENKINS-32445, also look for clouds that could support this label
        // the label is null for jobs without a label, same as when Jenkins itself asks the clouds
        return data.cloudCount(label) == 0;
    }

    // this function finds all triggered jobs that can't run on any nodes
    // because their triggering jobs trigger them with a label that is compatible
    // with no nodes - JENKINS-27588 - nor clouds - JENKINS-32445
    public List<TriggeredJob> getOrphanedTriggeredJobs() {
        JobData data = jobData();
        HashMap<AbstractProject<?, ?>, TriggeredJob> byTarget = new HashMap<>();
        for (Map.Entry<Label, HashMap<AbstractProject<?, ?>, TriggeredJob>> entry : data.triggered.entrySet()) {
            if (isOrphanedLabel(data, entry.getKey())) {
                for (TriggeredJob job : entry.getValue().values()) {
                    if (job.getTriggeredJob().isDisabled()) {
                        continue;
                    }
                    for (AbstractProject<?, ?> trigger : job.getTriggeringJobs()) {
                        if (trigger.isDisabled()) {
                            continue;
                        }
                        TriggeredJob existing = byTarget.get(job.getTriggeredJob());
                        if (existing == null) {
                            byTarget.put(job.getTriggeredJob(), new TriggeredJob(job.getTriggeredJob(), trigger));
                        } else {
                            existing.addTriggeringJob(trigger);
                        }
                    }
                }
            }
        }
        ArrayList<TriggeredJob> orphanedJobs = new ArrayList<>(byTarget.values());
        orphanedJobs.sort(Comparator.comparing(job -> job.getTriggeredJob().getFullDisplayName()));
        return orphanedJobs;
    }

    public Set<AbstractProject<?, ?>> getOrphanedDefaultValueJobs() {
        JobData data = jobData();
        HashSet<AbstractProject<?, ?>> orphanedJobs = new HashSet<AbstractProject<?, ?>>();
        for (Map.Entry<Label, List<AbstractProject<?, ?>>> entry : data.defaults.entrySet()) {
            if (isOrphanedLabel(data, entry.getKey())) {
                // all these triggered jobs are in trouble!
                entry.getValue().stream().filter(job -> !job.isDisabled()).forEach(orphanedJobs::add);
            }
        }
        var sorted = new ArrayList<>(orphanedJobs);
        sorted.sort(Comparator.comparing(job -> job.getFullDisplayName()));
        return new LinkedHashSet<>(sorted);
    }

    // this function finds all jobs that can't run on any nodes
    // because of labels (mis-)configuration
    public List<AbstractProject<?, ?>> getOrphanedJobs() {
        JobData data = jobData();
        ArrayList<AbstractProject<?, ?>> orphanedJobs = new ArrayList<AbstractProject<?, ?>>();
        for (AbstractProject<?, ?> job : data.jobs) {
            if (!(job instanceof TopLevelItem)) {
                // consider only TopLevelItem - not 100% sure why, though...
                continue;
            }

            if (!job.isDisabled() && isOrphanedLabel(data, job.getAssignedLabel())) {
                orphanedJobs.add(job);
            }
        }

        // sort list by jobs' full display names
        orphanedJobs.sort(Comparator.comparing(AbstractProject::getFullDisplayName));
        return orphanedJobs;
    }

    /**
     * @param label
     * @return a non-null Node if this and only this node can run jobs configured with label
     */
    private Node isSingleNode(JobData data, Label label) {
        List<Node> nodes = data.nodesFor(label);
        return nodes.size() == 1 && data.cloudCount(label) == 0 ? nodes.get(0) : null;
    }

    // this function finds all jobs that can run on only one node
    // because of labels (mis-)configuration, thus with a non-redundancy
    // issue
    public List<NodeData> getSingleNodeJobs() {
        JobData data = jobData();
        HashMap<Node, NodeData> tmpResult = new HashMap<Node, NodeData>();

        for (AbstractProject<?, ?> job : data.jobs) {
            if (!(job instanceof TopLevelItem) || job.isDisabled()) {
                // consider only TopLevelItem - not 100% sure why, though...
                continue;
            }

            // switch to a loop on job.getRelevantLabels() ?
            // that would make it applicable for hudson.matrix.MatrixProject.
            // On the other hand, maybe we could ignore MatrixProject and
            // try to process hudson.matrix.MatrixConfiguration, which are NOT TopLevelItem
            // but are apparently part of the getAllItems loop
            Label jobLabel = job.getAssignedLabel();
            Node node = isSingleNode(data, jobLabel);
            // that fact that the job can run on a single-node
            // is indicated by node being not null
            if (node != null) {
                if (!tmpResult.containsKey(node)) {
                    tmpResult.put(node, new NodeData(node));
                }
                tmpResult.get(node).addJob(job);
            }
        }

        // then scan the list of triggered jobs
        for (Map.Entry<Label, HashMap<AbstractProject<?, ?>, TriggeredJob>> entry : data.triggered.entrySet()) {
            List<TriggeredJob> enabledTargets = new ArrayList<>();
            for (TriggeredJob job : entry.getValue().values()) {
                if (job.getTriggeredJob().isDisabled()) {
                    continue;
                }
                TriggeredJob enabled = null;
                for (AbstractProject<?, ?> source : job.getTriggeringJobs()) {
                    if (source.isDisabled()) {
                        continue;
                    }
                    if (enabled == null) {
                        enabled = new TriggeredJob(job.getTriggeredJob(), source);
                    } else {
                        enabled.addTriggeringJob(source);
                    }
                }
                if (enabled != null) {
                    enabledTargets.add(enabled);
                }
            }
            if (enabledTargets.isEmpty()) {
                continue;
            }
            Node node = isSingleNode(data, entry.getKey());
            if (node != null) {
                if (!tmpResult.containsKey(node)) {
                    tmpResult.put(node, new NodeData(node));
                }
                tmpResult.get(node).addTriggeredJobs(enabledTargets);
            }
        }

        // then scan the list of jobs using default value for their Label parameter
        for (Map.Entry<Label, List<AbstractProject<?, ?>>> entry : data.defaults.entrySet()) {
            var enabledJobs =
                    entry.getValue().stream().filter(job -> !job.isDisabled()).toList();
            if (enabledJobs.isEmpty()) {
                continue;
            }
            Node node = isSingleNode(data, entry.getKey());
            if (node != null) {
                if (!tmpResult.containsKey(node)) {
                    tmpResult.put(node, new NodeData(node));
                }
                tmpResult.get(node).addJobsWithDefaultValue(enabledJobs);
            }
        }

        ArrayList<NodeData> result = new ArrayList<NodeData>(tmpResult.size());
        result.addAll(tmpResult.values());
        if (getEnabledOnly()) {
            result.forEach(NodeData::removeDisabledJobs);
            result.forEach(NodeData::removeDisabledTriggerSources);
            result.removeIf(NodeData::isEmpty);
        }
        // sort list by node names
        Collections.sort(result);
        return result;
    }

    /**
     * This function scans all jobs to find those that are
     * using nodes' self labels
     * @return a collection of NodeData
     */
    public Collection<NodeData> getNodesData() {
        JobData data = jobData();
        HashMap<LabelAtom, NodeData> tmpResult = new HashMap<LabelAtom, NodeData>();

        HashMap<LabelAtom, Node> nodesBySelfLabel = new HashMap<>();
        nodesBySelfLabel.put(Jenkins.get().getSelfLabel(), Jenkins.get());

        // prefill the results with all nodes
        tmpResult.put(Jenkins.get().getSelfLabel(), new NodeData(Jenkins.get()));
        for (Node node : Jenkins.get().getNodes()) {
            tmpResult.put(node.getSelfLabel(), new NodeData(node));
            nodesBySelfLabel.put(node.getSelfLabel(), node);
        }

        // This loop is directly inspired from hudson.model.Label.getTiedJobs()
        // Find all jobs that are using directly some nodes' self labels
        for (AbstractProject<?, ?> job : data.jobs) {
            if (!(job instanceof TopLevelItem)) {
                continue;
            }

            Label assignedLabel = job.getAssignedLabel();
            if (assignedLabel == null) {
                continue;
            }

            for (LabelAtom labelAtom : assignedLabel.listAtoms()) {
                if (nodesBySelfLabel.containsKey(labelAtom) && assignedLabel.matches(nodesBySelfLabel.get(labelAtom))) {
                    // ok, this corresponds to a node's self label. Let's use it
                    tmpResult.get(labelAtom).addJob(job);
                }
            }
        }

        // then scan the list of triggered jobs
        for (Map.Entry<Label, HashMap<AbstractProject<?, ?>, TriggeredJob>> entry : data.triggered.entrySet()) {
            for (LabelAtom labelAtom : entry.getKey().listAtoms()) {
                if (nodesBySelfLabel.containsKey(labelAtom)
                        && entry.getKey().matches(nodesBySelfLabel.get(labelAtom))) {
                    tmpResult.get(labelAtom).addTriggeredJobs(entry.getValue().values());
                }
            }
        }

        // then browse list of jobs with default values for a Label parameter
        for (Map.Entry<Label, List<AbstractProject<?, ?>>> entry : data.defaults.entrySet()) {
            for (LabelAtom labelAtom : entry.getKey().listAtoms()) {
                if (nodesBySelfLabel.containsKey(labelAtom)
                        && entry.getKey().matches(nodesBySelfLabel.get(labelAtom))) {
                    tmpResult.get(labelAtom).addJobsWithDefaultValue(entry.getValue());
                }
            }
        }

        ArrayList<NodeData> result = new ArrayList<NodeData>();
        result.addAll(tmpResult.values());
        if (getEnabledOnly()) {
            result.forEach(NodeData::removeDisabledJobs);
            result.forEach(NodeData::removeDisabledTriggerSources);
        }
        // sort nodes alphabetically by display name
        Collections.sort(result);
        return result;
    }

    private void listNodeLabels(
            JobData data, HashSet<LabelAtom> nodesSelfLabels, HashMap<LabelAtom, LabelAtomData> result, Node node) {
        // list only static labels, not dynamic labels nor the self-label
        // so do not call Node.getAssignedLabels(), instead replicate here
        // only the interesting part of this function, which is the Label.parse(getLabelString()) call
        for (LabelAtom label : Label.parse(node.getLabelString())) {
            if (nodesSelfLabels.contains(label)) {
                // skip label that corresponds to a node name
                // see getNodesData()
                continue;
            }
            if (!result.containsKey(label)) {
                result.put(label, data.atomData(label));
            }
            result.get(label).add(node);
        }
    }

    private void listCloudTemplateLabels(
            JobData data, Set<LabelAtom> nodesSelfLabels, HashMap<LabelAtom, LabelAtomData> result) {
        // Listing all available labels so that later the cloud template related lables can be picked from them
        for (Label label : Jenkins.get().getLabels()) {
            if (!label.getClouds().isEmpty()) {
                for (LabelAtom labelAtom : label.listAtoms()) {
                    if (!nodesSelfLabels.contains(labelAtom) && !result.containsKey(labelAtom)) {
                        result.put(labelAtom, data.atomData(labelAtom));
                    }
                }
            }
        }
    }
}
