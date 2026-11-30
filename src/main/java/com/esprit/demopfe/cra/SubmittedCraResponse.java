package com.esprit.demopfe.cra;

public record SubmittedCraResponse(long id, long userId, String firstName, String lastName,
                                   int year, int month, CraStatus status) {
}
