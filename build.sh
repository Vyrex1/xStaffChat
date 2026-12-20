#!/bin/sh
java -version && mvn -version && mvn -B clean package && echo "Done: target/xStaffChat-1.0.0.jar"
