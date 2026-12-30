/*
 * The MIT License
 *
 * Copyright (C) 2014, 2015 Dominique Brice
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

import hudson.model.AbstractProject;
import hudson.model.Computer;
import hudson.model.Label;
import hudson.model.ModelObject;
import hudson.model.Node;
import hudson.model.TopLevelItem;
import hudson.model.labels.LabelAtom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import jenkins.model.Jenkins;
import jenkins.plugins.linkedjobs.Messages;
import jenkins.plugins.linkedjobs.helpers.JobDisplayFilter;
import jenkins.plugins.linkedjobs.helpers.NodesHelper;
import jenkins.plugins.linkedjobs.model.JobsGroup;
import jenkins.plugins.linkedjobs.settings.GlobalSettings;
import org.kohsuke.accmod.Restricted;
import org.kohsuke.accmod.restrictions.NoExternalUse;

/**
 * For each Computer, Jenkins associates an object of this class to a Linked Jobs page
 * thanks to {@link jenkins.plugins.linkedjobs.extensions.ComputerExtension}.
 * <p>
 * This class is responsible for building and collecting the data necessary to build
 * this additional page.
 * @author dominiquebrice
 *
 */
public class ComputerLinkedJobsAction extends AbstractLinkedJobsAction {

    /**
     * The computer/node associated to this action
     */
    private final Computer computer;

    public ComputerLinkedJobsAction(Computer c) {
        // for now only store the computer reference
        // calculation is done when requested by display
        this.computer = c;
    }

    public String getTitle() {
        return Messages.ComputerLinkedJobsAction_Title(computer.getDisplayName());
    }

    public Node getNode() {
        return computer.getNode();
    }

    public ModelObject getOwner() {
        return computer;
    }

    public boolean getEnabledOnly() {
        return JobDisplayFilter.enabledOnly();
    }

    public boolean getShowSingleNodeJobs() {
        return GlobalSettings.get().getShowSingleNodeJobs();
    }

    public List<LabelAtom> getNodeLabels() {
        ArrayList<LabelAtom> result = new ArrayList<LabelAtom>();
        // list only static labels, not dynamic labels nor the node's self-label
        // so do not call Node.getAssignedLabels(), instead replicate here
        // only the interesting part of this function, which is the Label.parse(getLabelString()) call
        Node node = computer.getNode();
        if (node == null) {
            return Collections.emptyList();
        }

        for (LabelAtom label : Label.parse(node.getLabelString())) {
            if (node.getSelfLabel().equals(label)) {
                // skip label that corresponds to a node name
                // see getNodesData()
                continue;
            }
            result.add(label);
        }
        return result;
    }

    /**
     * Used by {@code ComputerLinkedJobsAction/index.jelly} to list jobs without an assigned label.
     * @return top-level jobs eligible to run on this agent without a label
     */
    @Restricted(NoExternalUse.class)
    public List<AbstractProject<?, ?>> getLabelLessJobs() {
        Node node = getNode();
        if (node == null || !NodesHelper.getNodesFor(null).contains(node)) {
            return List.of();
        }
        List<AbstractProject<?, ?>> jobs = new ArrayList<>();
        for (AbstractProject<?, ?> job : Jenkins.get().getAllItems(AbstractProject.class)) {
            if (job instanceof TopLevelItem
                    && job.getAssignedLabel() == null
                    && (!getEnabledOnly() || !job.isDisabled())) {
                jobs.add(job);
            }
        }
        jobs.sort(Comparator.comparing(AbstractProject::getFullDisplayName));
        return jobs;
    }

    // this function finds all jobs that can run only on this node because
    // of labels (mis-)configuration, thus with a potential non-redundancy
    // issue
    public List<JobsGroup> getExclusiveJobs(List<JobsGroup> groups) {
        List<JobsGroup> exclusive = new ArrayList<>();
        for (JobsGroup group : groups) {
            if (group.isSingleNode()) {
                exclusive.add(group);
            }
        }
        return exclusive;
    }

    // this function finds all jobs that could run on this node,
    // based on labels configuration, and groups them by label
    public List<JobsGroup> getLinkedJobs() {
        List<JobsGroup> groups = buildJobsGroups();
        if (getEnabledOnly()) {
            groups.forEach(JobsGroup::removeDisabledJobs);
            groups.forEach(JobsGroup::removeDisabledTriggerSources);
            groups.removeIf(JobsGroup::isEmpty);
        }
        return groups;
    }

    protected List<JobsGroup> buildResult(HashMap<Label, JobsGroup> tmpResult) {
        ArrayList<JobsGroup> result = new ArrayList<JobsGroup>(tmpResult.size());
        result.addAll(tmpResult.values());
        Collections.sort(result);
        return result;
    }

    protected boolean isLabelRelevant(Label jobLabel) {
        // can jobs configured with this label run on this node?
        // the node is null if the agent was deleted in the meantime, in which case no job can run on it
        return jobLabel != null && NodesHelper.getNodesFor(jobLabel).contains(computer.getNode());
    }
}
