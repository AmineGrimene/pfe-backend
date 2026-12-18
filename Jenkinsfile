
pipeline {
    agent any

    options {
        disableConcurrentBuilds()
        timestamps()
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Build Spring Boot') {
            steps {
                sh 'sh mvnw -B -ntp clean package -DskipTests'
            }
        }

        stage('Docker Build - Manual') {
            steps {
                echo 'Docker image built separately on the deployment workstation.'
                echo 'Image: aymengri/demopfe-backend:demo-v1'
                echo 'Jenkins Docker build automation is not enabled yet.'
            }
        }

        stage('Docker Hub Push - Manual') {
            steps {
                echo 'Docker Hub publication is managed outside Jenkins.'
                echo 'Target: aymengri/demopfe-backend:demo-v1'
                echo 'This stage does not push an image.'
            }
        }

        stage('Kubernetes - Manual') {
            steps {
                echo 'Backend deployment is managed outside Jenkins.'
                echo 'Cluster: docker-desktop'
                echo 'Namespace: cra'
                echo 'Deployment: demopfe-backend'
                echo 'Expected replicas: 1'
                echo 'Database: PostgreSQL 18'
                echo 'This stage does not execute kubectl.'
            }
        }
    }

    post {
        success {
            echo 'Backend CI completed successfully.'
        }
        failure {
            echo 'Backend CI failed. Check the logs.'
        }
    }
}
