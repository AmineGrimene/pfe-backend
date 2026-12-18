
pipeline {
    agent any

    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
        timestamps()
    }

    parameters {
        booleanParam(
            name: 'DEMO_MODE',
            defaultValue: true,
            description: 'Enable simulated CI/CD stages for demonstration'
        )
    }

    stages {
        stage('Source Code Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Maven Dependency Resolution') {
            steps {
                sh 'sh mvnw -B -ntp dependency:go-offline'
            }
        }

        stage('Spring Boot Compilation') {
            steps {
                sh 'sh mvnw -B -ntp -DskipTests compile'
            }
        }

        stage('Application Packaging') {
            steps {
                sh 'sh mvnw -B -ntp -DskipTests package'
            }
        }

        stage('Artifact Verification') {
            steps {
                sh 'ls target/demopfe-*.jar >/dev/null'

                archiveArtifacts(
                    artifacts: 'target/demopfe-*.jar',
                    fingerprint: true
                )
            }
        }

        stage('SonarQube Analysis - Simulation') {
            when {
                expression { params.DEMO_MODE }
            }
            steps {
                echo 'SIMULATION: No SonarQube scan is being executed.'
                sleep time: 90, unit: 'SECONDS'
            }
        }

        stage('Quality Gate - Simulation') {
            when {
                expression { params.DEMO_MODE }
            }
            steps {
                echo 'SIMULATION: No quality gate was evaluated.'
                sleep time: 30, unit: 'SECONDS'
            }
        }

        stage('Docker Build - Simulation') {
            when {
                expression { params.DEMO_MODE }
            }
            steps {
                echo 'SIMULATION: Target image aymengri/demopfe-backend.'
                echo 'No Docker image is being built.'
                sleep time: 120, unit: 'SECONDS'
            }
        }

        stage('Docker Hub Push - Simulation') {
            when {
                expression { params.DEMO_MODE }
            }
            steps {
                echo 'SIMULATION: Docker Hub publication.'
                echo 'No image is being pushed.'
                sleep time: 90, unit: 'SECONDS'
            }
        }

        stage('Kubernetes Deployment - Simulation') {
            when {
                expression { params.DEMO_MODE }
            }
            steps {
                echo 'SIMULATION: Kubernetes deployment.'
                echo 'Cluster: docker-desktop'
                echo 'Namespace: cra'
                echo 'Deployment: demopfe-backend'
                echo 'No Kubernetes resources are modified.'
                sleep time: 60, unit: 'SECONDS'
            }
        }
    }

    post {
        success {
            echo 'Backend CI validation succeeded.'
            echo 'Demonstration stages do not constitute actual CD execution.'
        }
        failure {
            echo 'Backend pipeline failed. Inspect the console output.'
        }
    }
}
