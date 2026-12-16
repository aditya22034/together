package com.together.game;

import java.util.List;
import static com.together.game.GameApi.Card;

final class IcebreakerDeck {
    private static final List<Card> CARDS = List.of(
        new Card("Your train leaves in ten minutes. Where are you going?", "A hill town in the clouds", "A city that never sleeps"),
        new Card("Pick a tiny superpower for the next week.", "Find anything you've lost", "Always know the perfect song"),
        new Card("You can bring one thing to a midnight picnic.", "A telescope", "A stack of homemade snacks"),
        new Card("Which surprise would make your day?", "A handwritten letter", "A last-minute adventure"),
        new Card("Which skill would you instantly learn?", "Play any song by ear", "Cook anything by taste"),
        new Card("Choose a new room for your home.", "A secret library", "A rooftop garden"),
        new Card("You get a day to invent something.", "A lift that travels sideways", "A pen that draws with light"),
        new Card("The weekend is completely free. What comes first?", "A long walk with no destination", "A movie marathon and takeaway"),
        new Card("Pick a gift from your future self.", "A photo of your happiest day", "A letter with one piece of advice"),
        new Card("Choose a seat for a long road trip.", "Driver with playlist control", "Passenger with the snack bag"),
        new Card("What would you rather host?", "A hilarious quiz night", "An elaborate dinner for friends"),
        new Card("Your phone lasts forever, with one catch.", "You can never take a photo", "You can never play a song"),
        new Card("Which memory would you bring back for a day?", "Your favourite school holiday", "The best trip you've ever taken"),
        new Card("How should the last hour of today go?", "Hot drink and a good story", "A walk under the stars")
    );

    private IcebreakerDeck() {}
    static GameApi.Card card(int index) { return CARDS.get(Math.floorMod(index, CARDS.size())); }
}
