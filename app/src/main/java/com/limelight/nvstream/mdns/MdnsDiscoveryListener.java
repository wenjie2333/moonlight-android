package com.limelight.nvstream.mdns;

public interface MdnsDiscoveryListener {
    boolean notifyComputerAdded(MdnsComputer computer);
    void notifyDiscoveryFailure(Exception e);
}
