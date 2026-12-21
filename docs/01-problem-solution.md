# 01 Problem and solution

## Problem

A local business (restaurant, clinic, salon) loses customers when a bad Google review stays unanswered. Owners do not check Google Maps every day. By the time they see a 1-star review, it has been public for days.

## Who has it

Small business owners with a Google Maps listing who use Telegram or WhatsApp every day and do not want another dashboard to check.

## Solution

Review Alert checks the business's Google reviews every hour. When a new negative review appears, the owner gets a Telegram message with the reviewer name, star rating, review text and an AI-written suggested reply they can copy and post.

## What already exists

An n8n prototype (SerpApi + Groq + Telegram + Supabase) works end to end for two businesses. The files are kept in `reference/`. This project rebuilds it as a proper Spring Boot product so it can serve real customers, with free and paid plans.

## Why rebuild in Spring Boot

- Per-business Telegram onboarding, login, plans and payments are product features, not workflow steps.
- Tests, version control and deployment are simpler in code.
- It is the stack Rani is targeting for Java backend and full-stack roles.

## Honest limits

- SerpApi is a paid scraping API. Hourly polling costs about 720 searches per business per month. The free plan of SerpApi gives 250 searches per month, so pricing and polling frequency are open decisions (see decisions.md).
- The official Google Business Profile API would remove scraping but needs owner verification. It is a later option.
