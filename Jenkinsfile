
pipeline {
    agent any

    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
    }

    parameters {
        booleanParam(
            name: 'RUN_SONAR',
            defaultValue: false,
            description: 'Analyze and enforce the quality gate'
        )
        booleanParam(
            name: 'PUBLISH_NEXUS',
            defaultValue: false,
            description: 'Publish the snapshot JAR and POM'
        )
        booleanParam(
            name: 'BUILD_IMAGE',
            defaultValue: false,
            description: 'Build using Docker BuildKit'
        )
        booleanParam(
            name: 'PUSH_IMAGE',
            defaultValue: false,
            description: 'Requires BUILD_IMAGE'
        )
        booleanParam(
            name: 'DEPLOY',
            defaultValue: false,
            description: 'Requires PUSH_IMAGE and docker-desktop context'
        )
        string(
            name: 'DOCKERHUB_USERNAME',
            defaultValue: '',
            description: 'Lowercase Docker Hub namespace'
        )
    }

    stages {

        stage('Checkout') {
            steps {
                checkout scm

                script {
                    if ((params.DEPLOY && !params.PUSH_IMAGE) ||
                        (params.PUSH_IMAGE && !params.BUILD_IMAGE)) {
                        error('DEPLOY requires PUSH_IMAGE, which requires BUILD_IMAGE')
                    }

                    if (params.BUILD_IMAGE) {
                        if (!(params.DOCKERHUB_USERNAME ==~ /[a-z0-9][a-z0-9_-]*/)) {
                            error('Set a valid DOCKERHUB_USERNAME')
                        }

                        def sha = sh(
                            script: 'git rev-parse --short=12 HEAD',
                            returnStdout: true
                        ).trim()

                        env.IMAGE = "${params.DOCKERHUB_USERNAME}/demopfe-backend:${sha}-${env.BUILD_NUMBER}"
                    }
                }
            }
        }

        stage('Build') {
            steps {
                echo 'Building backend without running automated tests'
                sh 'sh mvnw -B -ntp clean package -DskipTests'
            }
        }

        // Automated tests temporarily disabled.
        // No JUnit reports are published.

stage('Check SonarQube Connection') {
    when {
        expression { params.RUN_SONAR }
    }
    steps {
        withSonarQubeEnv('SonarQube') {
            sh '''
                echo "SonarQube URL: $SONAR_HOST_URL"

                echo "Checking SonarQube status..."
                curl -fsS --max-time 15 \
                  "$SONAR_HOST_URL/api/system/status"

                echo ""
                if [ -n "$SONAR_AUTH_TOKEN" ]; then
                    echo "SonarQube token: configured"
                else
                    echo "SonarQube token: MISSING"
                    exit 1
                fi
            '''
        }
    }
}


stage('SonarQube Analysis') {
    when {
        expression { params.RUN_SONAR }
    }

    steps {
        withSonarQubeEnv('SonarQube') {
            sh '''
                sh mvnw -B -ntp -e \
                  org.sonarsource.scanner.maven:sonar-maven-plugin:sonar \
                  -Dsonar.projectKey=demopfe-backend \
                  -Dsonar.projectName=demopfe-backend \
                  -Dsonar.sources=src/main/java \
                  -Dsonar.java.binaries=target/classes
            '''
        }
    }
}


        stage('Quality Gate') {
            when {
                expression { params.RUN_SONAR }
            }
            steps {
                timeout(time: 10, unit: 'MINUTES') {
                    waitForQualityGate abortPipeline: true
                }
            }
        }

        stage('Publish Maven artifact to Nexus') {
            when {
                expression { params.PUBLISH_NEXUS }
            }
            steps {
                withCredentials([
                    file(credentialsId: 'cra-nexus-settings', variable: 'MVN_SETTINGS'),
                    string(credentialsId: 'cra-nexus-url', variable: 'NEXUS_URL')
                ]) {
                    sh '''
                        case "$NEXUS_URL" in
                            https://*) ;;
                            *) exit 1 ;;
                        esac

                        set -- target/demopfe-*.jar
                        test "$#" -eq 1 && test -f "$1" || exit 1

                        sh mvnw -B -ntp -s "$MVN_SETTINGS" deploy:deploy-file \
                          -DrepositoryId=cra-snapshots \
                          -Durl="$NEXUS_URL" \
                          -DpomFile=pom.xml \
                          -Dfile="$1"
                    '''
                }
            }
        }

        stage('Build Docker image') {
            when {
                expression { params.BUILD_IMAGE }
            }
            steps {
                sh 'DOCKER_BUILDKIT=1 docker build -t "$IMAGE" .'
            }
        }

        stage('Push Docker image to Docker Hub') {
            when {
                expression { params.PUSH_IMAGE }
            }
            steps {
                withCredentials([
                    usernamePassword(
                        credentialsId: 'cra-dockerhub',
                        usernameVariable: 'HUB_USER',
                        passwordVariable: 'HUB_TOKEN'
                    )
                ]) {
                    sh '''
                        set +x

                        DOCKER_CONFIG="$(mktemp -d)"
                        export DOCKER_CONFIG
                        trap 'rm -rf "$DOCKER_CONFIG"' EXIT

                        printf '%s' "$HUB_TOKEN" | docker login \
                          -u "$HUB_USER" --password-stdin

                        docker push "$IMAGE"
                    '''
                }
            }
        }

        stage('Deploy to Kubernetes') {
            when {
                expression { params.DEPLOY }
            }
            steps {
                withCredentials([
                    file(credentialsId: 'cra-kubeconfig', variable: 'KUBECONFIG')
                ]) {
                    sh '''
                        kube() {
                            kubectl --context docker-desktop -n cra "$@"
                        }

                        kube get secret demopfe-secrets -o name

                        kube set image --local \
                          -f k8s/deployment.yaml \
                          backend="$IMAGE" \
                          -o yaml > target/deployment.yaml

                        kube apply \
                          -f k8s/configmap.yaml \
                          -f k8s/photos.yaml \
                          -f k8s/service.yaml \
                          -f target/deployment.yaml

                        kube rollout status \
                          deployment/demopfe-backend --timeout=5m
                    '''
                }
            }
        }
    }
}
