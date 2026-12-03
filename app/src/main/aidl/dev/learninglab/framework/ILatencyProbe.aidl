package dev.learninglab.framework;

import dev.learninglab.framework.IProbeCallback;

interface ILatencyProbe {
    int echo(String token);
    oneway void enqueue(String token, IProbeCallback callback);
    void waitForInputProbe(String token);
}
