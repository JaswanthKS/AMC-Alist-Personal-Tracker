# Security policy

## Reporting a vulnerability

Please do not open a public issue for a security problem. Email **contact@spacecuriosity.com** with a description and steps to reproduce. You will get a reply within a few days, and the fix will be credited to you if you like.

## What is in scope

- The Android app in this repository.
- How it stores and syncs data (Room on the device, Firebase Authentication and Firestore in the cloud).

## What is not in the repository

API tokens, signing keys and the Firebase configuration are never committed. They are listed in `.gitignore`. If you ever find one in the history, please report it the same way.
