# Label Linked Jobs Plugin

[![Build Status](https://ci.jenkins.io/buildStatus/icon?job=Plugins/label-linked-jobs/master)](https://ci.jenkins.io/job/plugins/job/label-linked-jobs/)
[![Jenkins Plugin](https://img.shields.io/jenkins/plugin/v/favorite-view.svg)](https://plugins.jenkins.io/label-linked-jobs/)
[![Jenkins Plugin Installs](https://img.shields.io/jenkins/plugin/i/favorite-view.svg?color=blue)](https://plugins.jenkins.io/label-linked-jobs/)

<a href="https://jenkins.io">
    <img width="400" src="https://www.jenkins.io/images/jenkins-logo-title-dark.svg" alt="Jenkins logo"> 
</a>

## What is it

This plugin can list all the labels and related jobs.

## Table of Contents

- [Get started](#get-started)
- [Configuration](#configuration)
  - [Configuration as Code](#configuration-as-code)
- [API](#api)
  - [Endpoint](#endpoint)
  - [Example request](#example-request)
  - [Response](#response)
- [Contributing](#contributing)
- [License](#license)

## Get started

[jcli](https://github.com/jenkins-zh/jenkins-cli) could help you upload this plugin into your Jenkins. The command is `jcli plugin upload`.

## Configuration

The settings are on their own page: **Manage Jenkins > Label Linked Jobs**. Users with Overall/Manage can change
them; users with Overall/SystemRead see them read-only. The page also links to the Labels Dashboard.

| Setting | What it does |
| --- | --- |
| Linked Jobs - Detailed projects list | Uncheck to see a condensed list of the projects on the Linked Jobs pages |
| Labels Dashboard - Detailed projects list | Uncheck to see condensed lists of jobs on the Labels Dashboard |
| Labels Dashboard - Label-less jobs | Check to list the jobs with no labels on the Labels Dashboard |
| List single-node/exclusive jobs | Check to list the jobs that can run on only one node (Labels Dashboard, Linked Jobs for nodes) |

> **Deprecated location:** earlier versions showed these settings in a "Linked Jobs Plugin Configuration" section of
> **Manage Jenkins > System** (Configure System). That section is gone. Saved values carry over unchanged, as they are
> stored in the same file (`jenkins.plugins.linkedjobs.settings.GlobalSettings.xml`). If you manage Jenkins with
> Configuration as Code, check your YAML after upgrading: the settings are no longer in the `unclassified` category
> (see [Configuration as Code](#configuration-as-code)).

### Configuration as Code

With the [Configuration as Code](https://plugins.jenkins.io/configuration-as-code/) plugin, set the same values in
YAML. They sit under the `labellinkedjobs` category, which matches the Label Linked Jobs page:

```yaml
labellinkedjobs:
  labelLinkedJobs:
    detailedView: true
    dashboardOrphanedJobsDetailedView: true
    showSingleNodeJobs: true
    showLabellessJobs: false
```

| Key | Setting |
| --- | --- |
| `detailedView` | Linked Jobs - Detailed projects list |
| `dashboardOrphanedJobsDetailedView` | Labels Dashboard - Detailed projects list |
| `showLabellessJobs` | Labels Dashboard - Label-less jobs |
| `showSingleNodeJobs` | List single-node/exclusive jobs |

All four default to `true`. **Manage Jenkins > Configuration as Code > View Configuration** shows the current values.

## API

### Endpoint

The plugin exposes a REST endpoint that returns information about Jenkins labels, nodes and their related jobs.
The response format is selected by the URL suffix: `json` or `xml`.

```http
GET http://localhost:8080/labelsdashboard/api/json
```

### Example request

Run this command against a Jenkins instance where the Label Linked Jobs plugin is installed:

```bash
curl -u USERNAME:API_TOKEN \
  "http://localhost:8080/labelsdashboard/api/json"
```

Replace `USERNAME` and `API_TOKEN` with your Jenkins username and API token. The Jenkins instance must be accessible at the specified URL.

### Response

The endpoint returns a JSON object with the `labels` and `nodes` arrays.

Example response:

```json
{
  "labels": [
    {
      "cloudsCount": 0,
      "description": "",
      "hasMoreThanOneJob": false,
      "jobs": [],
      "jobsCount": 0,
      "jobsWithLabelDefaultValue": [],
      "jobsWithLabelDefaultValueCount": 0,
      "label": "java",
      "labelURL": "label/java/",
      "nodesCount": 1,
      "pluginActiveForLabel": false,
      "triggeredJobs": [],
      "triggeredJobsCount": 0
    }
  ],
  "nodes": [
    {
      "hasMoreThanOneJob": false,
      "jobs": [],
      "jobsCount": 0,
      "jobsWithLabelDefaultValue": [],
      "jobsWithLabelDefaultValueCount": 0,
      "triggeredJobs": [],
      "triggeredJobsCount": 0,
      "labelURL": "label/master/",
      "name": "Jenkins",
      "nodeURL": "computer/(master)/"
    }
  ]
}
```

The values shown are illustrative. Actual values depend on the Jenkins configuration.

## Contributing

Contributions are what make the open source community such an amazing place to be learn, 
inspire, and create. Any contributions you make are **greatly appreciated**.

1.  Fork the Project
2.  Create your Feature Branch (`git checkout -b feature/AmazingFeature`)
3.  Commit your Changes (`git commit -m 'Add some AmazingFeature'`)
4.  Push to the Branch (`git push origin feature/AmazingFeature`)
5.  Open a Pull Request

## License

Distributed under the MIT License. See [LICENSE](LICENSE) for more information.
