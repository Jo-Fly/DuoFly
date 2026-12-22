package io.github.jofly.duofly.recognize

/**
 * Häufige Wörter je Sprache, vor allem kleine Wörter, die in fast jedem Satz vorkommen. Aus ihnen lernt
 * [LanguageModel] auch, welche Buchstabenfolgen für eine Sprache typisch sind.
 *
 * Deutsch ist keine Lernsprache, wird aber gebraucht, um die Übersetzung vom gelernten Satz zu trennen.
 */
internal object Vocabulary {
    const val GERMAN = "de"

    val latinScript: Map<String, String> by lazy {
        mapOf(
            "en" to EN, GERMAN to DE, "fr" to FR, "it" to IT, "es" to ES, "la" to LA, "cs" to CS,
        )
    }

    val cyrillicScript: Map<String, String> by lazy { mapOf("ru" to RU, "uk" to UK) }

    private const val EN = """
the a an and or but not no yes i you he she it we they me him her us them my your his its our their mine yours this
that these those who what where when why how which whose there here is are am was were be been being do does did done
doing have has had having can can't cannot could would will won't shall should must may might don't doesn't didn't
isn't aren't wasn't weren't haven't hasn't couldn't wouldn't shouldn't i'm you're he's she's it's we're they're i've
you've we've they've i'll you'll he'll she'll we'll they'll i'd that's what's there's let's to of in on at by for from
with without about into over under after before between through during against until again always never often sometimes
usually now then today tomorrow yesterday tonight soon already still just only also too very really quite almost more
most much many some any few little less every each all both other another same own first last next new old young good
bad better best big small large long short tall thin thick high low hot cold warm cool nice beautiful pretty ugly happy
sad tired angry hungry thirsty sick healthy clean dirty easy difficult expensive cheap rich poor strong weak fast slow
quickly slowly well right wrong ready busy free full empty open closed black white red blue green yellow brown gray
pink man men woman women boy boys girl girls child children baby people person friend friends family mother father mom
moms dad parents brother brothers sister sisters son sons daughter daughters husband wife uncle aunt grandmother
grandfather grandma grandpa cousin teacher student doctor name house home room bedroom kitchen bathroom garden door
window wall table chair bed school university office work job store shop market restaurant hotel hospital church station
train bus car bike plane airport street road city town country village river sea beach mountain forest tree flower pond
water milk coffee tea juice wine beer bread cheese butter egg eggs meat fish chicken soup salad rice fruit apple apples
orange potato sugar salt breakfast lunch dinner food cake ice cream dog dogs cat cats horse horses bird birds mouse cow
pig bear snake snakes elephant book books newspaper letter phone computer money ticket key bag clothes clothing shirt
dress pants shoes hat coat suit day days week month year years morning afternoon evening night hour minute time spring
summer autumn winter monday tuesday wednesday thursday friday saturday sunday weather rain snow sun one two three four
five six seven eight nine ten eleven twelve fifteen twenty hundred go goes going went gone come comes coming came want
wants wanted like likes liked love loves need needs know knows knew think thinks thought see sees saw seen look looks
looking eat eats eating ate drink drinks drinking drank sleep sleeps sleeping slept read reads reading write writes
writing wrote speak speaks speaking spoke say says said tell tells told ask asks asked answer give gives gave take takes
took make makes made buy buys bought sell sells sold pay play plays playing swim swims run runs running walk walks
walking live lives lived working works worked study studies learn learns find found lose lost leave leaves left stay
arrive wait help helps opens close start stop sit sits stand cook cooks wear wears put bring call called feel hear meet
remember forget understand use travel visit sing dance wash while because if than so as such enough maybe please thank
thanks sorry hello goodbye excuse welcome something nothing anything everything someone nobody everybody somewhere
together alone away back down up out off around behind near far afraid favorite important interesting different possible
head hair eyes eye face nose mouth lips ear ears hand hands foot feet leg arm heart ever yet though although unless instead whether once twice anyway perhaps probably
actually finally suddenly recently seriously especially surprisingly rather quite whole half enough few several certain
own such able allowed supposed told asked tried decided refused forgot realized noticed happened became seemed turned
moved kept held cut broke broken stolen stole chosen written spoken driven eaten hidden lost found built sent spent won
paid met led felt fell flew grew threw caught taught thought sold wearing trying getting having being making
taking coming talking standing sitting waiting watching cleaning buying selling fixing carrying following chasing hiding
employee employees customer customers manager boss lawyer nurse neighbor neighbors guest guests police thief wedding
party meeting birthday holiday vacation present gift idea question answer problem reason truth secret story song movie
game team rule law war peace power world government scientist scientists history science language word sentence church
museum library theater kitchen basement stairs roof furniture couch lamp blanket pillow bowl plate glass knife spoon
elevator building apartment suitcase umbrella costume hat gloves scarf sweater uncle nephew niece twins owner goose
squirrel rabbit monkey lion tiger wolf fox owl spider bee
"""

    private const val DE = """
der die das den dem des ein eine einen einem einer eines kein keine keinen keinem keiner und oder aber nicht nein ja ich
du er sie es wir ihr mich dich ihn uns euch mir dir ihm ihnen mein meine meinen meinem meiner dein deine deinen deiner
sein seine seinen seiner ihre ihren ihrem ihrer unser unsere unseren euer eure euren dieser diese dieses diesen diesem
jener jede jeder jedes jeden wer was wo wann warum wie welcher welche welches wohin woher wessen bin bist ist sind seid
war warst waren wart gewesen habe hast hat haben habt hatte hatten gehabt werde wirst wird werden werdet wurde wurden
werd kann kannst können könnt konnte könnte könnten muss musst müssen müsst musste will willst wollen wollt wollte soll
sollst sollen sollte darf dürfen mag magst mögen mögt möchte möchtest möchten möchtet zu zum zur von vom mit ohne für
aus bei beim nach in im ins an am ans auf über unter vor hinter neben zwischen durch gegen um bis seit während wegen
trotz dort hier da dann jetzt heute morgen gestern abends immer nie niemals oft manchmal meistens schon noch nur auch
sehr ganz ganzen viel viele vielen wenig wenige mehr etwas nichts alle alles alt alte alten neu neue neuen gut gute
guten besser schlecht groß große großen klein kleine kleinen lang lange kurz kurze schön schöne schönen hässlich jung
junge teuer teure teuren billig warm kalt heiß müde glücklich traurig krank gesund schnell langsam leicht schwer
schwierig einfach richtig falsch voll leer offen rot rote blau blaue grün gelb schwarz schwarze weiß braun mann männer
frau frauen kind kinder jungen mädchen baby mensch menschen leute freund freunde freundin freundinnen familie mutter
vater eltern bruder brüder schwester schwestern sohn söhne tochter töchter onkel tante oma opa großmutter großvater
lehrer lehrerin arzt ärztin name haus häuser hause wohnung zimmer schlafzimmer küche bad garten tür fenster tisch stuhl
bett schule universität büro arbeit geschäft laden markt restaurant hotel krankenhaus kirche bahnhof zug bus auto autos
fahrrad flugzeug flughafen straße stadt land dorf fluss meer strand berg wald baum blume zelt wasser milch kaffee tee
saft wein bier brot käse butter ei eier fleisch fisch suppe salat reis obst apfel äpfel kartoffeln zucker salz frühstück
mittagessen abendessen essen kuchen eis hund hunde katze katzen pferd pferde vogel vögel maus kuh schwein tier tiere bär
buch bücher zeitung brief handy computer geld schlüssel tasche kleidung hemd kleid hose schuhe hut mantel anzug tag tage
woche monat jahr jahre nachmittag abend nacht stunde uhr minute zeit frühling sommer herbst winter montag dienstag
mittwoch donnerstag freitag samstag sonntag wetter regen schnee sonne eins zwei drei vier fünf sechs sieben acht neun
zehn elf zwölf zwanzig hundert geht gehe gehen gehst ging gegangen kommt komme kommen kam gekommen macht mache machen
gemacht weißt wissen kennt kennen denke denkt glaube glaubt sehe sieht sehen gesehen isst esse gegessen trinkt trinke
trinken getrunken schläft schlafe schlafen liest lese lesen gelesen schreibt schreibe schreiben geschrieben spricht
spreche sprechen sagt sage sagen gesagt fragt fragen antwort gibt gebe geben gegeben nimmt nehme nehmen genommen kauft
kaufe kaufen gekauft verkauft bezahlen spielt spiele spielen schwimmt schwimmen läuft laufe laufen wohnt wohne wohnen
lebt leben arbeitet arbeite arbeiten lernt lerne lernen findet finden verloren bleibt bleiben wartet warten hilft helfen
sitzt sitzen steht stehen kocht kochen trägt tragen bringt bringen hört hören trifft treffen reise reisen beenden weil
wenn als ob dass denn damit bevor nachdem bitte danke hallo tschüss entschuldigung vielleicht zusammen allein wieder
zurück stattdessen spaziergang romantisch romantische romantischen lieber gern gerne kopf haare augen auge gesicht nase
mund hand hände fuß füße bein herz angst recht
"""

    private const val FR = """
le la les l' un une des du de d' au aux et ou mais ne n' pas non oui je j' tu il elle on nous vous ils elles me m' te t'
se s' lui leur leurs moi toi eux mon ma mes ton ta tes son sa ses notre nos votre vos ce cet cette ces c' ça cela qui
que qu' quoi où quand pourquoi comment combien quel quelle quels quelles dont suis es est sommes êtes sont étais était
étions étaient été être ai as a avons avez ont avais avait avaient eu avoir vais vas va allons allez vont aller allé
allée fais fait faisons faites font faire peux peut pouvons pouvez peuvent pouvoir veux veut voulons voulez veulent
vouloir voudrais voudrait dois doit devons devez doivent devoir faut sais sait savons savez savent savoir connais
connaît viens vient venons venez viennent venir venu dans sur sous avec sans pour par chez entre devant derrière après
avant pendant depuis vers contre jusque ici là y en maintenant aujourd'hui demain hier toujours jamais souvent parfois
déjà encore aussi très trop plus moins beaucoup peu assez bien mal mieux tout toute tous toutes autre autres même chaque
quelque quelques plusieurs rien personne grand grande grands petit petite petits bon bonne bons mauvais beau belle beaux
belles joli jolie jeune vieux vieille nouveau nouvelle gros grosse long longue court haut chaud chaude froid froide cher
chère chers facile difficile heureux heureuse triste fatigué fatiguée malade content contente gentil gentille
intelligent rapide lent propre sale plein vide ouvert fermé rouge bleu bleue vert verte jaune noir noire blanc blanche
homme hommes femme femmes garçon garçons fille filles enfant enfants bébé gens ami amis amie amies famille mère père
parents frère frères sœur sœurs fils mari oncle tante grand-mère grand-père cousin professeur étudiant médecin nom
maison appartement chambre cuisine salle bain jardin porte fenêtre table chaise lit école université bureau travail
magasin marché restaurant hôtel hôpital église gare train bus voiture voitures vélo avion aéroport rue route ville pays
village rivière mer plage montagne forêt arbre fleur fleurs tente eau lait café thé jus vin bière pain fromage beurre
œuf œufs viande poisson poulet soupe salade riz fruit pomme pommes sucre sel petit-déjeuner déjeuner dîner gâteau glace
croissant chien chiens chat chats cheval chevaux oiseau oiseaux souris vache animal animaux ours livre livres journal
lettre téléphone ordinateur argent clé sac valise vêtements chemise robe pantalon chaussures chapeau manteau jour jours
semaine mois an ans année matin après-midi soir nuit heure heures minute temps printemps été automne hiver lundi mardi
mercredi jeudi vendredi samedi dimanche pluie neige soleil deux trois quatre cinq six sept huit neuf dix onze douze
vingt cent mange manges mangeons mangez mangent manger mangé bois boit buvons buvez boivent boire dors dort dorment
dormir lis lisent lire écris écrit écrivent écrire parle parles parlons parlez parlent parler dis dit disent dire
demande donne donnez prends prend prenons prenez prennent prendre achète achètent acheter vends joue jouent jouer nage
nager cours courir marche marcher habite habites habitons habitez habitent travaille travailles travaillent travailler
étudie apprend trouve perdu reste attends attend aide ouvre assis mets met aime aimes aimons aimez aiment aimer adore
préfère regarde regardent écoute entends voir vois voit voyage entrer entre sortir parce comme si car donc alors merci
bonjour salut bonsoir revoir plaît excusez pardon peut-être ensemble seul loin près peur faim soif raison tort tête
cheveux yeux œil visage nez bouche main pied cœur
"""

    private const val IT = """
il lo la i gli le l' un uno una un' di del dello della dei degli delle dell' a al allo alla ai agli alle all' da dal
dalla dai dalle in nel nello nella nei negli nelle nell' su sul sulla sui sulle con per tra fra e ed o ma non no sì io
tu lui lei noi voi loro mi ti ci vi si me te mio mia miei mie tuo tua tuoi tue suo sua suoi sue nostro nostra nostri
nostre vostro vostra vostri vostre questo questa questi queste quello quella quelli quelle quel quei chi che cosa cos'
dove dov' quando perché come com' quanto quanta quanti quante quale quali sono sei è siamo siete ero era eravamo erano
stato stata stati essere ho hai ha abbiamo avete hanno avevo aveva avevano avuto avere vado vai va andiamo andate vanno
andare andato faccio fai fa facciamo fate fanno fare fatto posso puoi può possiamo potete possono potere voglio vuoi
vuole vogliamo volete vogliono volere vorrei vorresti vorrebbe vorremmo vorreste vorrebbero devo devi deve dobbiamo
dovete devono so sai sa sappiamo sanno conosco conosce vengo vieni viene veniamo venite vengono sto stai sta stiamo
stanno qui qua lì là adesso ora oggi domani ieri sempre mai spesso già ancora anche molto molta molti molte troppo più
meno poco pochi abbastanza bene male meglio tutto tutta tutti tutte altro altra altri stesso ogni qualche niente nulla
nessuno qualcosa qualcuno grande grandi piccolo piccola piccoli buono buona buoni buon cattivo bello bella belli belle
bel brutto giovane vecchio vecchia nuovo nuova lungo lunga corto alto alta basso caldo calda freddo fredda caro cara
cari facile difficile felice felici triste stanco stanca malato contento contenta simpatico intelligente veloce lento
pulito sporco pieno vuoto aperto chiuso rosso rossa blu verde giallo nero nera bianco bianca romantico romantica
romantiche uomo uomini donna donne ragazzo ragazzi ragazza ragazze bambino bambini bambina bambine persona persone gente
amico amici amica amiche famiglia madre padre genitori fratello fratelli sorella sorelle figlio figli figlia figlie
marito moglie zio zia nonna nonno cugino insegnante studente medico dottore nome casa case appartamento camera cucina
bagno giardino porta finestra tavolo sedia sedie letto scuola università ufficio lavoro negozio mercato ristorante
albergo ospedale chiesa stazione treno autobus macchina macchine bicicletta aereo aeroporto strada via città paese fiume
mare spiaggia montagna bosco albero fiore fiori acqua latte caffè tè succo vino birra pane formaggio burro uovo uova
carne pesce pollo zuppa insalata riso frutta mela mele arancia zucchero sale colazione pranzo cena cene cibo torta
gelato gelati cane cani gatto gatti cavallo uccello topo mucca animale animali libro libri giornale lettera telefono
computer soldi chiave borsa valigia vestiti camicia vestito pantaloni scarpe cappello cappotto giorno giorni settimana
mese anno anni mattina pomeriggio sera notte ore minuto tempo primavera estate autunno inverno lunedì martedì mercoledì
giovedì venerdì sabato domenica pioggia neve sole due tre quattro cinque sette otto nove dieci undici dodici venti cento
mangio mangi mangia mangiamo mangiate mangiano mangiare mangiato bevo bevi beve beviamo bevete bevono bere dormo dormi
dorme dormono dormire leggo leggi legge leggono leggere scrivo scrivi scrive scrivono scrivere parlo parli parla
parliamo parlate parlano parlare dico dici dice dicono dire detto chiedo do dai dà danno dare prendo prendi prende
prendiamo prendete prendono prendere compro compri compra comprano comprare vendo gioco gioca giocano giocare nuoto
nuota corro corre correre cammino cammina passeggiata abito abiti abita abitano abitare vivo vive lavori lavora lavorano
lavorare studio studia studiano studiare imparo trovo trova perso resto aspetto aspetta aiuto apro apre porto mette
metto amo ami ama amano piace piacciono preferisco preferisce guardo guarda guardano ascolto ascolta sento sente vedo
vedi vede vediamo vedono vedere visto viaggio finire finito finisco quindi allora così invece se mentre dopo prima
durante senza sotto sopra dentro fuori vicino lontano insieme solo sola davvero grazie prego ciao buongiorno buonasera
arrivederci scusi scusa favore forse paura fame sete ragione testa capelli occhi occhio viso naso bocca mano mani piede
piedi cuore
"""

    private const val ES = """
el la los las lo un una unos unas de del al a y e o u pero no sí yo tú él ella usted nosotros nosotras vosotros ellos
ellas ustedes me te se nos os le les mi mis tu tus su sus nuestro nuestra nuestros nuestras vuestro mío mía este esta
estos estas ese esa esos esas aquel aquella esto eso qué que quién quien dónde donde cuándo cuando por para con sin en
sobre entre hasta desde hacia contra según durante porque como cómo cuánto cuántos cuántas cuál cuáles soy eres es somos
son era eras éramos eran fue fueron sido ser estoy estás está estamos están estaba estaban estar he has ha hemos han
haber hay había tengo tienes tiene tenemos tienen tenía tener voy vas va vamos van ir ido hago haces hace hacemos hacen
hacer hecho puedo puedes puede podemos pueden poder quiero quieres quiere queremos quieren querer quisiera debo debes
debe deben sé sabes sabe sabemos saben saber conozco conoce vengo vienes viene vienen venir aquí allí ahí ahora hoy
mañana ayer siempre nunca veces ya todavía también tampoco muy mucho mucha muchos muchas demasiado más menos poco pocos
bastante bien mal mejor peor todo toda todos todas otro otra otros mismo cada algún alguno alguna algunos nada nadie
algo alguien grande grandes gran pequeño pequeña pequeños bueno buena buenos buen malo mala bonito bonita feo joven
viejo vieja nuevo nueva nuevos largo larga corto alto alta bajo caliente frío fría caro cara caros barato fácil difícil
feliz felices triste cansado cansada enfermo contento contenta simpático inteligente rápido lento limpio sucio lleno
vacío abierto cerrado rojo roja azul azules verde amarillo negro negra blanco blanca hombre hombres mujer mujeres niño
niños niña niñas chico chica bebé persona personas gente amigo amigos amiga amigas familia madre padre padres hermano
hermanos hermana hermanas hijo hijos hija hijas esposo esposa tío tía abuela abuelo primo profesor profesora estudiante
médico nombre casa casas apartamento cuarto habitación cocina baño jardín puerta ventana mesa silla cama escuela
universidad oficina trabajo tienda mercado restaurante hotel hospital iglesia estación tren autobús coche coches carro
bicicleta avión aeropuerto calle ciudad país pueblo río mar playa montaña bosque árbol flor flores agua leche café té
jugo zumo vino cerveza pan queso mantequilla huevo huevos carne pescado pollo sopa ensalada arroz fruta manzana manzanas
naranja azúcar sal desayuno almuerzo cena comida pastel helado perro perros gato gatos caballo caballos pájaro ratón
vaca animal animales oso libro libros periódico carta teléfono computadora ordenador dinero llave bolso maleta ropa
camisa vestido pantalones zapatos sombrero abrigo traje día días semana mes año años tarde noche hora horas minuto
tiempo primavera verano otoño invierno lunes martes miércoles jueves viernes sábado domingo lluvia nieve sol uno dos
tres cuatro cinco seis siete ocho nueve diez once doce veinte cien comes come comemos comen comer bebo bebes bebe
bebemos beben beber duermo duermes duerme duermen dormir leo lees lee leen leer escribo escribes escribe escriben
escribir hablo hablas habla hablamos hablan hablar digo dices dice dicen decir dicho pregunta doy das da dan dar tomo
toma toman tomar compro compras compra compran comprar vendo vende juego juega juegan jugar nado corro corre correr
camino camina caminar vivo vives vive vivimos viven vivir trabajas trabaja trabajan trabajar estudio estudias estudia
estudian estudiar aprendo aprende encuentro encuentra perdido espero espera ayuda abro abre llevo lleva llevan pongo
pone amo ama aman gusta gustan encanta prefiero prefiere miro mira miran escucho escucha oigo veo ves ve vemos ven ver
viaje viajar si mientras después antes cerca lejos dentro fuera debajo arriba abajo juntos solo sola gracias hola adiós
buenas perdón disculpe favor quizás tal vez miedo hambre sed razón cabeza pelo ojos ojo nariz boca mano manos pie pies
corazón
"""

    private const val LA = """
et sed non minime ita quoque etiam aut vel atque neque nec ne in ad ab a ex e cum sine sub pro per post ante inter de
apud trans propter ego tu is ea id nos vos me te se mihi tibi sibi nobis vobis meus mea meum mei meae meam meos meas
tuus tua tuum tui tuam tuos suus sua suum suam suos noster nostra nostrum nostri nostros vester vestra vestrum eius
eorum hic haec hoc hunc hanc hi hae ille illa illud illi illum illam ipse qui quae quod quis quid quem quam cur ubi
quando quomodo quot unde quo cuius quantum sum es est sumus estis sunt eram erat erant esse fui fuit habeo habes habet
habemus habetis habent habere volo vis vult volumus vultis volunt velle nolo noli nolite possum potes potest possumus
potestis possunt posse debeo debes debet debemus debent soleo soles solet solent solere licet oportet placet placent eo
it imus itis eunt ire venio venis venit venimus venitis veniunt venire femina feminae feminam feminas vir viri virum
viros puer pueri puerum pueros puella puellae puellam puellas infans infantem infantes iuvenis iuvenes senex senes homo
homines pater patrem patres mater matrem matres parentes frater fratrem fratres soror sororem sorores filius filii
filium filios filia filiae filiam filias familia familiam amicus amici amicum amicos amica amicae amicam avus avia
coniunx maritus uxor uxorem magister magistra discipulus discipuli discipula medicus medica dominus domina servus nomen
nomina marcus livia stephanus lesbia corinna domus domi domum villa villam casa cubiculum cubiculo culina balneum hortus
horto hortum porta fenestra mensa mensam sella lectus lecto schola ludus ludo universitas officium taberna forum foro
templum templa thermae via viam viae urbs urbem urbe urbes oppidum patria terra mare flumen silva mons insula piscina
piscinam romae roma romam italia italiae germania graecia hispania gallia california americae america novum eboracum
aqua aquam lac vinum vino panem panis caseum ovum ova caro carnem piscis pisces cibus cibum cibos cena cenam crustulum
crustula prandium ientaculum pomum poma malum mala fructus holera olera canis canem canes feles felem equus equum equi
avis avem aves mus mures psittacus psittaci psittacum psittacos mustela mustelae mustelas ursus ursi animal animalia
serpens bos sus liber libri librum libros epistula epistulam epistulas litteras pecunia pecuniam clavis vestis vestes
vestimentum vestimenta tunica togam toga calcei calceos soleas pallium dies diem hodie heri cras nunc semper numquam
saepe interdum mane vesperi noctu nox hora annus annos mensis hieme aestate vere autumno tempestas pluit ningit sol luna
unus una unum duo duae duos duas tres tria quattuor quinque sex septem octo novem decem multi multae multa multos multas
multum pauci paucos omnes omnia alius alia alii alter nullus nullum magnus magna magnum magnam magnos parvus parva
parvum parvam bonus bona bonum bonos malus novus nova novam vetus pulcher pulchra pulchrum pulchram foedus altus alta
longus brevis calidus calida frigidus frigida carus cara felix laetus laeta laeti tristis iratus irata irati fessus
fessa fessi aegrotus aeger sanus ebrius ebria ebrii sobrius callidus callida callidas stultus perfidus perfida perfidi
strenuus ignavus sordidus sordida mundus purus plenus vacuus ruber albus alba albi niger nigra caeruleus viridis
iucundus iucunda commodus difficilis facilis edo edis edit edimus editis edunt edere bibo bibis bibit bibimus bibitis
bibunt bibere dormio dormis dormit dormimus dormitis dormiunt dormire lego legis legit legimus legunt legere scribo
scribis scribit scribunt scribere loquor loqueris loquitur loquuntur loqui dico dicis dicit dicunt dicere studeo studes
studet student studere habito habitas habitat habitamus habitatis habitant habitare laboro laboras laborat laborant
laborare ludis ludit ludunt ludere nato natas natat natant natare curro currit currunt currere ambulo ambulat ambulant
ambulare sedeo sedet sedent sedere sto stat stant stare emo emis emit emunt emere vendo vendit vendunt vendere do das
dat dant dare donum dona fero fert ferunt ferre gero geris gerit gerunt gerere amo amas amat amamus amant amare video
vides videt videmus vident videre audio audis audit audiunt audire coquo coquit coquunt coquere purgo purgas purgat
purgant purgare lavo lavat lavant lavare verro verrit verrere reddo reddit reddere interficit cantat canto cantant
saltat saltant clamat ridet flet furtim rapit rapiunt pugnat pugnant sacrificat sacrificare orat orant deus dei deos dea
discipulos discipulum discipulam discipulas magistrum magistri doceo docet docent docere disco discit discunt discere
monet laudat vocat narrat narrare fabula fabulam fabulas credo credit credere peto petit petunt lateo latet iaceo iacet
custodit ducit mitto mittit pono ponit capio capit facio facis facit faciunt facere fecit ago agit gaudeo gaudet timeo
timet timent maneo manet manere teneo tenet sentit aperit claudit intrat exit abit redit surgit cadit frangit quaerit
quaero invenit rogo rogat rogant respondet nescio scio scit scire puto putat paratus parata parat vivo vivit vivunt
moritur nascitur mox primum deinde semel bis ter solus sola quisque nemo nihil aliquid locus loco miles milites rex
regina pistor mercator nauta poeta agricola fur fures leo lupus lupi capra anser navis navem currus gladius corpus
caput oculus oculi manus pes cor vox verbum verba lingua linguam latine latina latinam
peregrinator peregrinatores bene male lente celeriter cito fortiter suaviter simul tamen igitur itaque nam enim autem
iam adhuc tantum valde nimis satis fere procul prope salve salvete vale valete gratias ago quaeso ecce hic illic ibi huc
"""

    private const val CS = """
a i ale nebo ne ano já ty on ona ono my vy oni ony mě mne mi mně tě ti tobě ho jeho mu jemu ji jí ní nás nám vás vám je
jich jim se si můj moje má mé mého mou moji mých tvůj tvoje tvá tvé tvou tvoji svůj svoje své svou svého její náš naše
našeho váš vaše vašeho jejich ten ta to toho té tu tom tím tento tato toto tyto tenhle tahle tohle tamten kdo co kde kdy
proč jak jaký jaká jaké který která které kolik čí kam odkud jsem jsi jsme jste jsou nejsem nejsi není nejsme nejste
nejsou byl byla bylo byli byly být budu budeš bude budeme budete budou nebudu nebude mám máš máme máte mají nemám nemáš
nemá nemáme nemají měl měla mít chci chceš chce chceme chcete chtějí nechci nechce chtěl chtěla můžu mohu můžeš může
můžeme můžete mohou můžou nemůžu nemůže musím musíš musí musíme musíte nemusí smím umím umíš umí vím víš ví víme víte
vědí nevím neví znám zná jdu jdeš jde jdeme jdete jdou jít jedu jede jedou jet chodí v ve na do z ze s k ke o od pro za
před po pod nad u mezi bez při přes podle kolem tady tam teď dnes zítra včera vždy vždycky nikdy často někdy už ještě
také taky jen jenom velmi moc příliš více víc méně málo hodně mnoho několik dobře špatně lépe všichni všechno všechny
každý každá každou jiný jiná nic nikdo něco někdo velký velká velké velkou malý malá malé malou dobrý dobrá dobré dobrou
špatný špatná krásný krásná krásné hezký hezká ošklivý mladý mladá starý stará staré nový nová nové novou dlouhý dlouhá
krátký vysoký vysoká nízký horký studený studená teplý drahý drahá levný těžký lehký šťastný šťastná smutný smutná
unavený unavená nemocný nemocná zdravý chytrý chytrá hloupý rychlý pomalý čistý špinavý plný prázdný otevřený zavřený
červený červená modrý modrá zelený zelená žlutý černý černá bílý bílá hnědý muž muži muže žena ženy ženu ženě kluk kluci
chlapec holka holky holku dívka dívky dítě děti dětí miminko lidé lidi člověk kamarád kamarádka přítel přátelé
přítelkyně rodina rodinu matka matky matku máma mámy mámu otec otce táta tátu rodiče bratr bratra bratři sestra sestry
sestru syn syna synové dcera dcery dceru manžel manželka strýc teta babička babičku dědeček učitel učitelka student
studentka lékař doktor jméno jmenuje jmenuju jmenuji jmenuješ dům domy domu doma domů byt pokoj ložnice kuchyně kuchyni
koupelna zahrada zahradu zahradě dveře okno okna stůl stole židle postel posteli škola školy školu škole univerzita
kancelář práce práci obchod obchodu trh restaurace restauraci hotel nemocnice kostel nádraží vlak autobus auta auto kolo
letadlo letiště ulice město města městě země vesnice řeka moře pláž hora hory les lese strom stromy strome květina
květiny voda vody vodu mléko kávu káva čaj džus víno pivo piva chléb chleba sýr máslo vejce maso ryba ryby rybu kuře
polévka polévku salát rýže ovoce jablko jablka pomeranč cukr sůl snídaně snídani oběd večeře večeři jídlo dort zmrzlina
zmrzlinu pes psa psi kočka kočky kočku kůň koně pták ptáci myš myši kráva krávy prase had hadi hada medvěd zvíře zvířata
kniha knihy knihu noviny dopis telefon počítač peníze klíč klíče taška tašku oblečení košile košili šaty kalhoty boty
klobouk kabát den dny dní týden měsíc rok roky let ráno odpoledne večer noc noci hodina hodiny hodin minuta čas jaro
léto podzim zima zimě pondělí úterý středa středu čtvrtek pátek sobota sobotu neděle neděli počasí déšť prší sníh sněží
slunce jeden jedna jedno dva dvě tři čtyři pět šest sedm osm devět deset dvacet sto jím jíš jíme jíte jedí jíst jedl
jedla piju piji piješ pije pijeme pijí pít spím spí spát čtu čteš čte čteme čtou číst píšu píše píšou psát mluvím mluvíš
mluví mluvit říkám říká říct řekl dělám děláš dělá děláme dělají dělat kupuju kupuje koupit koupil prodává hraju hraje
hrají hrát plavu plave plavat běhá běží běhat bydlím bydlíš bydlí bydlet žije žít pracuju pracuji pracuje pracují
pracovat studuje učí učím hledám hledá čeká čekám pomáhá otevírá sedí stojí leží nosí vaří vařit miluju miluji miluje
mluvíme rád ráda rádi líbí chutná dívá poslouchá slyším slyší vidím vidíš vidí vidět viděl cestuje protože když jestli
že aby než tak potom pak děkuji děkuju prosím ahoj nashledanou promiňte možná spolu sám sama blízko daleko strach hlad
rozumím rozumíš rozumí rozumíme nerozumím otázka otázku otázce odpověď odpovědět zavřel zavřela otevřel ztratil našel
hrad zámek most kousek kytara kytaru hudba hudbu jízdenka jízdenku kufr kufry doleva doprava rovně zahnout jezdit bojím
bojíš bojí bojíme se venku uvnitř venkov venkově obraz kreslí maluje volat zavolat nejbližší nejlepší větší menší starší
soused sousedé sousedka pavouk veverka liška vlk kachna čepice rukavice ponožky svetr polštář lžíce vidlička nůž talíř
hrnek sklenice lampa koberec skříň schody střecha nábytek narozeniny vánoce dárek dárky svatba škoda jasně samozřejmě
bohužel konečně najednou právě skoro úplně docela trochu žízeň pravda pravdu hlava vlasy oči oko ruka ruce noha nohy srdce
"""

    private const val RU = """
и а но или не нет да я ты он она оно мы вы они меня мне мной тебя тебе его ему ним её ей ней нас нам вас вам их им ними
мой моя моё мои моего моей мою твой твоя твоё твои свой своя свою наш наша наше наши ваш ваша ваше ваши это этот эта эти
этого этой эту тот та те то кто что чего кому где когда почему как какой какая какое какие сколько чей чья чьё куда
откуда зачем есть был была было были быть буду будешь будет будем будете будут у в во на с со к ко о об от до из за под
над перед при для без через между после около здесь тут там сейчас сегодня завтра вчера всегда никогда часто иногда уже
ещё тоже также только очень слишком больше меньше много мало несколько хорошо плохо лучше все всё весь вся каждый каждая
другой другая ничего никто что-то кто-то могу можешь может можем можете могут хочу хочешь хочет хотим хотите хотят хотел
хотела должен должна должны надо нужно нужен нужна можно нельзя знаю знаешь знает знаем знаете знают думаю думает люблю
любишь любит любим любите любят нравится нравятся живу живёшь живёт живём живёте живут жили работаю работаешь работает
работают учусь учится изучаю читаю читаешь читает читают пишу пишет пишут говорю говоришь говорит говорят сказал ем ешь
ест едим едите едят пью пьёшь пьёт пьют сплю спит спят иду идёшь идёт идём идут еду едет едут хожу ходит покупаю
покупает купил купила продаёт продаётся играю играет играют плавает бегает вижу видит слышу смотрю смотрит слушаю
готовит открыл сидит стоит лежит ждёт помогает взял дай дайте мужчина мужчины мужчину женщина женщины женщину мальчик
мальчики мальчика девочка девочки девочку девушка ребёнок дети детей человек люди людей друг друзья друга подруга семья
семью мама мамы маму папа папы отец мать родители брат брата братья сестра сестры сестру сын сына дочь дочери муж жена
жену дядя тётя бабушка бабушку дедушка учитель учительница студент студентка врач имя зовут дом дома доме домой квартира
квартире комната комнате кухня кухне ванная сад саду дверь окно стол столе стул кровать школа школе школу университет
работа работу работе магазин магазине рынок ресторан ресторане гостиница больница церковь вокзал поезд автобус машина
машину машины велосипед самолёт аэропорт улица улице город городе города страна деревня река море пляж гора лес лесу
дерево цветок цветы вода воду воды молоко кофе чай сок вино пиво хлеб сыр масло яйцо яйца мясо рыба рыбу курица суп
салат рис фрукты яблоко яблоки апельсин сахар соль завтрак обед ужин еда торт мороженое собака собаки собаку кошка кошки
кошку кот кота лошадь птица птицы мышь корова животное животные медведь книга книги книгу газета газету письмо телефон
компьютер деньги ключ ключи сумка одежда одежду рубашка платье брюки обувь туфли шапка пальто костюм день дни дней
неделя месяц год года лет утро утром вечер вечером ночь ночью час часа часов минута время весна весной лето летом осень
зима зимой зимняя понедельник вторник среда четверг пятница суббота воскресенье погода дождь снег солнце один одна одно
два две три четыре пять шесть семь восемь девять десять пятнадцать двадцать сто большой большая большое большие
маленький маленькая маленькое хороший хорошая хорошее плохой красивый красивая красивое молодой молодая старый старая
старое новый новая новое новые длинный короткий высокий высокая толстый тонкий горячий холодный холодно тёплый жарко
дорогой дорогая дешёвый трудный лёгкий счастливый грустный усталый больной здоровый умный умная быстрый быстро медленно
чистый грязный красный красная синий зелёный жёлтый чёрный чёрная белый белая голубой потому если чтобы пока поэтому
спасибо пожалуйста привет здравствуйте свидания извините вместе далеко близко русский русски английский английски голова
волосы глаза лицо рука руки нога сердце лёд огонь совы понимаю понимаешь понимает понимаем понимаете понял вопрос вопросы ответ ответить закрыл закрыла открыла
открыт открыта открыто закрыт закрыта потерял нашёл замок мост кусок гитара гитаре музыка музыку билет билеты стоит чемодан
чемоданы налево направо прямо повернуть боюсь боишься боится боимся боятся устал устала устали рисует рисую звонить звонит
позвонил позвонить ближайший лучший сосед соседи соседка волк лиса заяц паук утка перчатки носки свитер ложка вилка нож
тарелка чашка стакан лампа ковёр шкаф лестница крыша мебель праздник подарок подарки свадьба конечно наверное наконец вдруг
почти совсем немного обычно вместо который которая которое которые такой такая сам сама самый самая ничто нигде везде
"""

    private const val UK = """
і й та а але або чи не ні так я ти він вона воно ми ви вони мене мені мною тебе тобі його йому ним її їй нею нас нам вас
вам їх їм ними мій моя моє мої мого моєї мою твій твоя твоє твої свій своя свою наш наша наше наші ваш ваша ваше ваші
їхній це цей ця ці цього цієї цю той те ті хто що чого кому де коли чому як який яка яке які скільки чий чия куди
звідки навіщо є був була було були бути буду будеш буде будемо будете будуть у в на з зі із до від о об за під над перед
при для без через між після біля тут там зараз сьогодні завтра вчора завжди ніколи часто іноді вже ще теж також тільки
лише дуже занадто більше менше багато мало кілька добре погано краще всі все весь кожен кожна інший інша нічого ніхто
щось хтось можу можеш може можемо можете можуть хочу хочеш хоче хочемо хочете хочуть хотів хотіла повинен повинна мушу
треба потрібно потрібен можна знаю знаєш знає знаємо знаєте знають думаю думає люблю любиш любить любимо любите люблять
подобається подобаються живу живеш живе живемо живете живуть жили працюю працюєш працює працюють вчуся вчиться вивчаю
читаю читаєш читає читають пишу пише пишуть говорю говориш говорить говорять розмовляю розмовляє сказав їм їси їсть їмо
їдять п'ю п'єш п'є п'ють сплю спить сплять йду йдеш йде йдемо йдуть їду їде їдуть ходжу ходить купую купує купив купила
продає продається граю грає грають плаває бігає бачу бачить чую дивлюся дивиться слухаю готує відкрив сидить стоїть
лежить чекає допомагає взяв дай дайте чоловік чоловіки чоловіка жінка жінки жінку хлопець хлопчик хлопчики дівчина
дівчата дівчинка дівчинку дитина діти дітей людина люди людей друг друзі друга подруга сім'я родина родину мама мами
маму тато тата батько мати батьки брат брата брати сестра сестри сестру син сина дочка доньки дружина дядько тітка
бабуся бабусю дідусь вчитель вчителька студент студентка лікар ім'я звати дім дому вдома додому будинок будинку квартира
квартирі кімната кімнаті кухня кухні ванна сад саду двері вікно стіл столі стілець ліжко школа школі школу університет
робота роботу роботі магазин магазині крамниця ринок ресторан ресторані готель лікарня церква вокзал поїзд потяг автобус
машина машину автомобіль велосипед літак аеропорт вулиця вулиці місто місті міста країна село річка море пляж гора ліс
лісі дерево квітка квіти вода воду води молоко кава каву чай сік вино пиво хліб сир масло яйце яйця м'ясо риба рибу
курка суп борщ салат рис фрукти яблуко яблука апельсин цукор сіль сніданок обід вечеря їжа торт морозиво собака собаки
собаку кішка кішки кіт кота коти кінь птах птахи миша корова тварина тварини ведмідь книга книги книгу книжка газета
газету лист телефон комп'ютер гроші ключ ключі сумка одяг сорочка сукня штани взуття туфлі капелюх пальто костюм день
дні днів тиждень місяць рік роки років ранок вранці вечір ввечері ніч вночі година години годин хвилина час весна
навесні літо влітку осінь зима взимку понеділок вівторок середа четвер п'ятниця субота неділя погода дощ сніг сонце один
одна одне два дві три чотири п'ять шість сім вісім дев'ять десять двадцять сто великий велика велике великі маленький
маленька маленьке гарний гарна гарне красивий поганий молодий молода старий стара старе новий нова нове нові довгий
короткий високий висока товстий тонкий гарячий холодний холодно теплий дорогий дорога дешевий важкий легкий щасливий
щаслива сумний втомлений хворий здоровий розумний розумна швидкий швидко повільно чистий брудний червоний червона синій
зелений жовтий чорний чорна білий біла блакитний бо тому якщо щоб поки дякую будь ласка привіт добрий побачення вибачте
разом далеко близько український українська українською англійська англійською голова волосся очі обличчя рука руки нога
серце розумію розумієш розуміє розуміємо розумієте зрозумів питання відповідь відповісти зачинив зачинила відчинив
відчинено відчинені зачинено загубив знайшов замок міст шматок гітара гітарі музика музику квиток квитки коштує валіза
валізи ліворуч праворуч прямо повернути боюся боїшся боїться боїмося бояться втомився втомилася втомилися малює малюю
дзвонити дзвонить подзвонив подзвонити найближчий найближча найкращий сусід сусіди сусідка вовк лисиця заєць павук качка
рукавички шкарпетки светр ложка виделка ніж тарілка чашка склянка лампа килим шафа сходи дах меблі свято подарунок
подарунки весілля звичайно мабуть нарешті раптом майже зовсім трохи зазвичай замість який яка яке які такий така сам
сама самий ніде скрізь надворі вареники тітка тітку готує готую живуть стоїть
"""
}
