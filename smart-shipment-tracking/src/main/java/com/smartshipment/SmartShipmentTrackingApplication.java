package com.smartshipment;

import com.smartshipment.security.AdminPasswords;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SmartShipmentTrackingApplication {

	public static void main(String[] args) {
		if (args.length > 0 && "--hash-admin-password".equals(args[0])) {
			if (args.length != 1) {
				System.err.println("Run --hash-admin-password without passing a password as an argument.");
				System.exit(1);
				return;
			}
			if (!AdminPasswords.printHash()) System.exit(1);
			return;
		}
		SpringApplication.run(SmartShipmentTrackingApplication.class, args);
	}

}
