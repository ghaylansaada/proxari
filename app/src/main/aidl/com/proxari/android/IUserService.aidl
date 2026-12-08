// IUserService.aidl
package com.proxari.android;

// Declare any non-default types here with import statements

interface IUserService {
    void destroy() = 16777114; // Required for Shizuku cleanup
    void runShellCommand(String cmd) = 1;
}