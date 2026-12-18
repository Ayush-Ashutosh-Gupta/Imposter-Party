package com.example.data.repository

import com.example.data.model.Category

object WordBank {
    val defaultCategories = listOf(
        Category(
            id = "movies",
            name = "Movies & TV",
            iconEmoji = "🎬",
            description = "Iconic blockbusters, series, and animated hits",
            words = listOf(
                "Inception", "Titanic", "Harry Potter", "Jurassic Park", "The Matrix",
                "Shrek", "Barbie", "Star Wars", "Finding Nemo", "Oppenheimer",
                "Spider-Man", "The Avengers", "Avatar", "The Lion King", "Frozen",
                "Stranger Things", "Breaking Bad", "Game of Thrones", "Wednesday",
                "Squid Game", "Gladiator", "Pirates of the Caribbean", "Toy Story",
                "Interstellar", "The Dark Knight", "Forrest Gump", "Monsters Inc",
                "Back to the Future", "The Hunger Games", "Ratatouille", "Coco"
            )
        ),
        Category(
            id = "animals",
            name = "Animals & Wildlife",
            iconEmoji = "🦁",
            description = "Wild beasts, ocean creatures, and pets",
            words = listOf(
                "Penguin", "Chameleon", "Kangaroo", "Octopus", "Platypus",
                "Bald Eagle", "Great White Shark", "Peacock", "Sloth", "Giant Panda",
                "Flamingo", "Giraffe", "Koala", "Hippopotamus", "Hedgehog",
                "Chimpanzee", "Electric Eel", "Polar Bear", "Cheetah", "Komodo Dragon",
                "Hummingbird", "Meerkat", "Walrus", "Red Panda", "Armadillo",
                "Capybara", "Snow Leopard", "Golden Retriever", "Chihuahua", "Otter"
            )
        ),
        Category(
            id = "food",
            name = "Food & Treats",
            iconEmoji = "🍕",
            description = "Street foods, delicacies, desserts & drinks",
            words = listOf(
                "Pepperoni Pizza", "Sushi Roll", "Double Cheeseburger", "Guacamole & Chips",
                "Boba Milk Tea", "Crispy Tacos", "Espresso Shot", "Croissant",
                "Cotton Candy", "Spicy Ramen", "Chocolate Fondue", "Waffles & Syrup",
                "Ice Cream Sundae", "Pancake Stack", "Donut with Sprinkles", "French Fries",
                "Nachos Supreme", "Cinnamon Roll", "Avocado Toast", "Churros",
                "Burrito", "Hot Dog", "Milkshake", "Apple Pie", "Popcorn"
            )
        ),
        Category(
            id = "objects",
            name = "Everyday Objects",
            iconEmoji = "💡",
            description = "Household items, tools, and gadgets",
            words = listOf(
                "Toothbrush", "Alarm Clock", "Umbrella", "Sunglasses", "Microwave Oven",
                "Keychain", "Backpack", "Wireless Headphones", "Thermal Water Bottle",
                "TV Remote Control", "Desk Lamp", "Coffee Mug", "Toaster",
                "Hair Dryer", "Flashlight", "Smart Watch", "Power Bank",
                "Screwdriver", "Mirror", "Passport", "Guitar", "Suitcase"
            )
        ),
        Category(
            id = "places",
            name = "Famous Places",
            iconEmoji = "🏛️",
            description = "World wonders, monuments, and iconic cities",
            words = listOf(
                "Eiffel Tower", "Taj Mahal", "Great Wall of China", "Statue of Liberty",
                "Grand Canyon", "Roman Colosseum", "Pyramids of Giza", "Mount Everest",
                "Niagara Falls", "Sydney Opera House", "Times Square", "Big Ben",
                "Machu Picchu", "Golden Gate Bridge", "Venice Canals", "Las Vegas Strip",
                "Mount Fuji", "Santorini", "Hollywood Sign", "Stonehenge"
            )
        ),
        Category(
            id = "characters",
            name = "Pop Characters",
            iconEmoji = "🦸",
            description = "Superheroes, game legends, and fairy tales",
            words = listOf(
                "Super Mario", "Batman", "Pikachu", "Sherlock Holmes", "Darth Vader",
                "Iron Man", "Sonic the Hedgehog", "James Bond", "SpongeBob SquarePants",
                "Spider-Man", "Goku", "Wolverine", "Gandalf", "Yoda",
                "Wonder Woman", "Lara Croft", "Captain Jack Sparrow", "Mickey Mouse",
                "Deadpool", "Godzilla", "Hulk", "Thor", "Wednesday Addams"
            )
        ),
        Category(
            id = "jobs",
            name = "Occupations & Roles",
            iconEmoji = "💼",
            description = "Professions, secret agents, and wild careers",
            words = listOf(
                "Astronaut", "Secret Detective", "Submarine Captain", "Stage Magician",
                "Master Chocolatier", "Archaeology Explorer", "Undercover Spy",
                "Deep Sea Diver", "Stunt Performer", "Air Traffic Controller",
                "Wildlife Photographer", "Brain Surgeon", "Race Car Driver",
                "Sommelier", "Lighthouse Keeper", "Bounty Hunter", "Game Developer"
            )
        ),
        Category(
            id = "hobbies",
            name = "Sports & Hobbies",
            iconEmoji = "🎸",
            description = "Fun pastimes, extreme sports, and games",
            words = listOf(
                "Scuba Diving", "Rock Climbing", "Late Night Karaoke", "Paper Origami",
                "Skateboarding", "Gourmet Baking", "Archery", "Salsa Dancing",
                "Oil Painting", "Skydiving", "Surfing", "Chess Tournament",
                "Pottery Wheel", "Gardening", "Snorkeling", "Bowling"
            )
        )
    )

    val defaultPrompts = listOf(
        "Describe your word with only one emoji and one sound effect.",
        "Give a clue that sounds unrelated to your word, then defend it.",
        "Ask the next player a tricky question about their word.",
        "Name three things your word is NOT as fast as you can.",
        "Tell a tiny story that includes your word without saying it.",
        "Use only two words to hint at your secret word."
    )
}
