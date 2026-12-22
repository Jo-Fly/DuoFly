package io.github.jofly.duofly.recognize

import io.github.jofly.duofly.data.Language

/** Selbst geschriebene Übungssätze, um die Spracherkennung zu messen. */
object Sentences {
    class Entry(val language: Language, val interfaceLanguage: String, val sentence: String, val meaning: String?)

    /** Jede Zeile ein Satz in acht Sprachen: en, de, fr, it, es, cs, ru, uk. */
    private const val TABLE = """
The cat sleeps under the table.|Die Katze schläft unter dem Tisch.|Le chat dort sous la table.|Il gatto dorme sotto il tavolo.|El gato duerme debajo de la mesa.|Kočka spí pod stolem.|Кошка спит под столом.|Кіт спить під столом.
Tomorrow we will go to the sea.|Morgen fahren wir ans Meer.|Demain nous irons à la mer.|Domani andremo al mare.|Mañana iremos a la playa.|Zítra pojedeme k moři.|Завтра мы поедем на море.|Завтра ми поїдемо на море.
I don't have time.|Ich habe keine Zeit.|Je n'ai pas le temps.|Non ho tempo.|No tengo tiempo.|Nemám čas.|У меня нет времени.|У мене немає часу.
Her brother plays the guitar.|Ihr Bruder spielt Gitarre.|Son frère joue de la guitare.|Suo fratello suona la chitarra.|Su hermano toca la guitarra.|Její bratr hraje na kytaru.|Её брат играет на гитаре.|Її брат грає на гітарі.
Who closed the window?|Wer hat das Fenster geschlossen?|Qui a fermé la fenêtre ?|Chi ha chiuso la finestra?|¿Quién cerró la ventana?|Kdo zavřel okno?|Кто закрыл окно?|Хто зачинив вікно?
This castle is very old.|Dieses Schloss ist sehr alt.|Ce château est très ancien.|Questo castello è molto antico.|Este castillo es muy antiguo.|Ten hrad je velmi starý.|Этот замок очень старый.|Цей замок дуже старий.
Do you want a piece of cake?|Möchtest du ein Stück Kuchen?|Veux-tu un morceau de gâteau ?|Vuoi un pezzo di torta?|¿Quieres un trozo de pastel?|Chceš kousek dortu?|Хочешь кусок торта?|Хочеш шматок торта?
It is raining outside.|Draußen regnet es.|Il pleut dehors.|Fuori piove.|Está lloviendo afuera.|Venku prší.|На улице идёт дождь.|Надворі йде дощ.
I am buying apples and pears.|Ich kaufe Äpfel und Birnen.|J'achète des pommes et des poires.|Compro mele e pere.|Compro manzanas y peras.|Kupuji jablka a hrušky.|Я покупаю яблоки и груши.|Я купую яблука і груші.
We are tired.|Wir sind müde.|Nous sommes fatigués.|Siamo stanchi.|Estamos cansados.|Jsme unavení.|Мы устали.|Ми втомилися.
Please speak more slowly.|Sprechen Sie bitte langsamer.|Parlez plus lentement, s'il vous plaît.|Parli più lentamente, per favore.|Hable más despacio, por favor.|Prosím, mluvte pomalu.|Говорите медленнее, пожалуйста.|Говоріть повільніше, будь ласка.
She is cooking dinner.|Sie kocht das Abendessen.|Elle prépare le dîner.|Lei prepara la cena.|Ella prepara la cena.|Vaří večeři.|Она готовит ужин.|Вона готує вечерю.
I don't understand this question.|Ich verstehe diese Frage nicht.|Je ne comprends pas cette question.|Non capisco questa domanda.|No entiendo esta pregunta.|Nerozumím té otázce.|Я не понимаю этот вопрос.|Я не розумію це питання.
My aunt works in a hospital.|Meine Tante arbeitet im Krankenhaus.|Ma tante travaille à l'hôpital.|Mia zia lavora in ospedale.|Mi tía trabaja en el hospital.|Moje teta pracuje v nemocnici.|Моя тётя работает в больнице.|Моя тітка працює в лікарні.
Where is the nearest train station?|Wo ist der nächste Bahnhof?|Où est la gare la plus proche ?|Dov'è la stazione più vicina?|¿Dónde está la estación más cercana?|Kde je nejbližší nádraží?|Где ближайший вокзал?|Де найближчий вокзал?
Grandfather reads the newspaper.|Großvater liest die Zeitung.|Grand-père lit le journal.|Il nonno legge il giornale.|El abuelo lee el periódico.|Dědeček čte noviny.|Дедушка читает газету.|Дідусь читає газету.
Hi, how are you?|Hallo, wie geht's?|Salut, ça va ?|Ciao, come stai?|Hola, ¿cómo estás?|Ahoj, jak se máš?|Привет, как дела?|Привіт, як справи?
The bear loves honey.|Der Bär liebt Honig.|L'ours adore le miel.|L'orso ama il miele.|Al oso le encanta la miel.|Medvěd miluje med.|Медведь любит мёд.|Ведмідь любить мед.
How much does the ticket cost?|Wie viel kostet die Fahrkarte?|Combien coûte le billet ?|Quanto costa il biglietto?|¿Cuánto cuesta el billete?|Kolik stojí ta jízdenka?|Сколько стоит билет?|Скільки коштує квиток?
My son is a student.|Mein Sohn ist Student.|Mon fils est étudiant.|Mio figlio è studente.|Mi hijo es estudiante.|Můj syn je student.|Мой сын студент.|Мій син студент.
Yesterday it was warm.|Gestern war es warm.|Hier, il faisait chaud.|Ieri faceva caldo.|Ayer hizo calor.|Včera bylo teplo.|Вчера было тепло.|Вчора було тепло.
They live in the countryside.|Sie wohnen auf dem Land.|Ils habitent à la campagne.|Abitano in campagna.|Viven en el campo.|Bydlí na venkově.|Они живут за городом.|Вони живуть за містом.
The door is open.|Die Tür ist offen.|La porte est ouverte.|La porta è aperta.|La puerta está abierta.|Dveře jsou otevřené.|Дверь открыта.|Двері відчинені.
That is a beautiful picture.|Das ist ein schönes Bild.|C'est un beau tableau.|È un bel quadro.|Es un cuadro bonito.|To je krásný obraz.|Это красивая картина.|Це гарна картина.
The girl is drawing a house.|Das Mädchen zeichnet ein Haus.|La fille dessine une maison.|La ragazza disegna una casa.|La niña dibuja una casa.|Ta dívka kreslí dům.|Девочка рисует дом.|Дівчинка малює будинок.
You have to turn left.|Sie müssen links abbiegen.|Vous devez tourner à gauche.|Deve girare a sinistra.|Tiene que girar a la izquierda.|Musíte zahnout doleva.|Вам нужно повернуть налево.|Вам треба повернути ліворуч.
We are afraid of spiders.|Wir haben Angst vor Spinnen.|Nous avons peur des araignées.|Abbiamo paura dei ragni.|Tenemos miedo de las arañas.|Bojíme se pavouků.|Мы боимся пауков.|Ми боїмося павуків.
Their suitcases are too heavy.|Ihre Koffer sind zu schwer.|Leurs valises sont trop lourdes.|Le loro valigie sono troppo pesanti.|Sus maletas pesan demasiado.|Jejich kufry jsou příliš těžké.|Их чемоданы слишком тяжёлые.|Їхні валізи занадто важкі.
Why didn't you call me?|Warum hast du mich nicht angerufen?|Pourquoi tu ne m'as pas appelé ?|Perché non mi hai chiamato?|¿Por qué no me llamaste?|Proč jsi mi nezavolal?|Почему ты мне не позвонил?|Чому ти мені не подзвонив?
The soup is still hot.|Die Suppe ist noch heiß.|La soupe est encore chaude.|La zuppa è ancora calda.|La sopa todavía está caliente.|Ta polévka je ještě horká.|Суп ещё горячий.|Суп ще гарячий.
"""

    private const val LATIN_TABLE = """
Mustela ebria in triclinio saltat.|The drunk weasel dances in the dining room.
Livia litteras ad fratrem scribit.|Livia writes a letter to her brother.
Magister discipulos severe monet.|The teacher warns the students sternly.
Cur lacrimas, puella?|Why are you crying, girl?
Viatores fessi in taberna quiescunt.|The tired travelers rest in the tavern.
Quot horas dormis?|How many hours do you sleep?
Avia fabulas nobis narrat.|Grandmother tells us stories.
Milites urbem custodiunt.|The soldiers guard the city.
Canis meus cibum semper petit.|My dog always begs for food.
Ventus navem pellit.|The wind drives the ship.
Aestate in villa habitamus.|In summer we live in the country house.
Nemo mihi credit.|Nobody believes me.
Cena iam parata est.|Dinner is already prepared.
Equi albi celeriter currunt.|The white horses run quickly.
Fures pecuniam celant.|The thieves hide the money.
Quando Romam venies?|When will you come to Rome?
Salvete, amici!|Hello, friends!
Femina flores in horto colligit.|The woman gathers flowers in the garden.
Estne haec tunica tua?|Is this your tunic?
Heri cum patruo cenavi.|Yesterday I dined with my uncle.
Leo in silva latet.|The lion hides in the forest.
Bibliothecam saepe visitamus.|We often visit the library.
Vesperi musicam audire malo.|In the evening I prefer to listen to music.
Puer pigrus est.|The boy is lazy.
Licinia et Marcus non sunt molesti.|Licinia and Marcus are not annoying.
Rogat ubi templum sit.|He asks where the temple is.
Decem anseres in via stant.|Ten geese stand in the road.
Serpens sub saxo iacet.|The snake lies under the rock.
Pistor nobis panem dat.|The baker gives us bread.
Noctu lupos audimus.|At night we hear wolves.
"""

    private const val GREEK_TABLE = """
Η γάτα κοιμάται κάτω από το τραπέζι.|The cat sleeps under the table.
Δεν έχω χρόνο.|I don't have time.
Ποιος έκλεισε το παράθυρο;|Who closed the window?
"""

    /** Englischkurse für Fortgeschrittene zeigen keine Übersetzung. */
    val englishOnly: List<String> = """
Our scientists discovered a mysterious planet.
The bartender refused to serve the pirates.
He would rather sell his guitar than borrow money.
Unless you apologize, she will cancel the wedding.
The skeletons in the museum look surprisingly friendly.
My therapist recommends daily walks.
They haven't repaired the elevator yet.
Could you please lower your voice?
The plumber arrived two hours late.
This recipe requires fresh basil and patience.
Nobody warned me about the raccoons.
She convinced the judge to postpone the trial.
Employees must wash their hands before returning.
If I were you, I would quit immediately.
The librarian whispered something suspicious.
Whose umbrella did you steal?
Zombies rarely complain about the weather.
I regret buying this ridiculous costume.
The children were chased by an enormous goose.
Have you ever unlocked a door with a hairpin?
""".trim().lines()

    val withMeaning: List<Entry> by lazy {
        val fromTable = TABLE.trim().lines().flatMap { line ->
            val (en, de, fr, it, es) = line.split('|')
            val (cs, ru, uk) = line.split('|').drop(5)
            listOf(
                Entry(Language.ENGLISH, "de", en, de), Entry(Language.FRENCH, "de", fr, de),
                Entry(Language.ITALIAN, "de", it, de), Entry(Language.SPANISH, "de", es, de),
                Entry(Language.CZECH, "en", cs, en), Entry(Language.RUSSIAN, "en", ru, en),
                Entry(Language.UKRAINIAN, "en", uk, en),
            )
        }
        fromTable + pairs(LATIN_TABLE, Language.LATIN) + pairs(GREEK_TABLE, Language.GREEK)
    }

    private fun pairs(table: String, language: Language) = table.trim().lines().map { line ->
        val (sentence, meaning) = line.split('|')
        Entry(language, "en", sentence, meaning)
    }
}
