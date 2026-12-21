# Android development image: JDK + Android SDK + emulator.
# Used for building, testing, adb (USB / Wi-Fi) and a headless emulator.
FROM eclipse-temurin:21-jdk-noble

ARG UID=1000
ARG GID=1000

# Keep these in sync with app/build.gradle.kts (compileSdk) and the AVD in ./dev
ARG CMDLINE_TOOLS_BUILD=17093898
ARG PLATFORM="platforms;android-37.2"
ARG BUILD_TOOLS="build-tools;37.0.0"
ARG SYSTEM_IMAGE="system-images;android-37.0;google_apis;x86_64"

ENV ANDROID_HOME=/opt/android-sdk \
    ANDROID_SDK_ROOT=/opt/android-sdk \
    ANDROID_EMULATOR_HOME=/home/dev/.android \
    ANDROID_AVD_HOME=/home/dev/.android/avd
ENV PATH=${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools:${ANDROID_HOME}/emulator:${PATH}

# unzip/curl/git for tooling; the rest are shared libs the emulator needs, even headless.
RUN apt-get update && apt-get install -y --no-install-recommends \
        unzip curl git ca-certificates usbutils \
        libpulse0 libnss3 libxcomposite1 libxcursor1 libxdamage1 libxi6 libxtst6 \
        libxrandr2 libxkbfile1 libasound2t64 libdbus-1-3 libgl1 libegl1 libdrm2 libgbm1 \
    && rm -rf /var/lib/apt/lists/*

# Non-root user matching the host user, so files written to the bind-mounted
# project are owned by you. /home/dev is backed by a named volume
# (Gradle cache, adb keys, emulator AVDs survive container restarts).
RUN (id -u ${UID} >/dev/null 2>&1 && userdel -r $(id -nu ${UID}) || true) \
    && (getent group ${GID} || groupadd -g ${GID} dev) \
    && useradd -m -d /home/dev -u ${UID} -g ${GID} -s /bin/bash dev \
    && mkdir -p /home/dev/.android/avd /home/dev/.gradle \
    && mkdir -p ${ANDROID_HOME} \
    && chown -R ${UID}:${GID} /home/dev ${ANDROID_HOME}

USER dev

# Installed as the dev user (not root + chown, which would duplicate the SDK in a layer).
RUN mkdir -p ${ANDROID_HOME}/cmdline-tools \
    && curl -fsSL -o /tmp/cmdline-tools.zip \
        https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_BUILD}_latest.zip \
    && unzip -q /tmp/cmdline-tools.zip -d /tmp/cmdline-tools \
    && mv /tmp/cmdline-tools/cmdline-tools ${ANDROID_HOME}/cmdline-tools/latest \
    && rm -rf /tmp/cmdline-tools /tmp/cmdline-tools.zip

RUN yes | sdkmanager --licenses > /dev/null \
    && sdkmanager --install platform-tools "${PLATFORM}" "${BUILD_TOOLS}" emulator "${SYSTEM_IMAGE}" > /dev/null \
    && sdkmanager --list_installed

WORKDIR /workspace
