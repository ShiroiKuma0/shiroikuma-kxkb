package com.urik.keyboard.service

/**
 * Hand-written English preferences between words that share their taps on a cluster board, keyed on the
 * word before (白い熊, 2026-12-19). See [ContextPeerRanker], which applies them.
 *
 * A rule reads: "after one of [Rule.after], [Rule.prefer] leads when one of [Rule.over] would otherwise".
 * It fires only when both words are among the words the taps spell in full, so the table needs no
 * knowledge of the bands: on a board where "me" and "we" sit on different keys the rule is simply never
 * asked. The groups come from running the whole `en.urik` against the 3+2 board's bands (153 groups with
 * two common members); the rules cover those where the previous word really decides.
 *
 * A key in [Rule.after] is one word ("give") or two ("goal is"); the two-word key is asked first.
 *
 * Deliberately conservative. A previous word that goes with both members ("know me" / "know we",
 * "is in" / "is it") is in NEITHER list, and the order the bar already had stands. No rule may contradict
 * another — `EnglishContextRulesTest` checks the whole table for that.
 */
object EnglishContextRules {
    /** Stands in [Rule.after] for the start of a sentence. */
    const val START = "^"

    class Rule(val prefer: String, val over: Set<String>, val after: Set<String>)

    private fun words(text: String): Set<String> = text.split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()

    private val rules = mutableListOf<Rule>()

    private fun rule(prefer: String, over: String, after: Set<String>) {
        rules += Rule(prefer, words(over), after)
    }

    // ---- Word classes -------------------------------------------------------------------------------

    /** What a bare verb follows: "to", the modals, the do-auxiliaries and their contractions. */
    private val BASE_VERB = words(
        """
        to will would can could should must might may shall
        won't wouldn't can't cannot couldn't shouldn't mustn't
        do does did don't doesn't didn't
        i'll you'll we'll they'll he'll she'll it'll that'll
        let's gonna wanna gotta
        """
    )

    private val I_YOU_WE_THEY = words("i you we they")

    /** Prepositions an object pronoun follows — without those a clause also follows ("after we", "as we"). */
    private val PREPOSITIONS = words(
        """
        with for from at by about without behind against near around upon toward towards beside
        except to of on in into onto over under
        """
    )

    /** Verbs that take a person as their object ("show me", "tell him"). */
    private val OBJECT_VERBS = words(
        """
        show shows showed showing give gives gave giving tell tells told telling let lets letting
        help helps helped helping call calls called calling ask asks asked asking send sends sent sending
        make makes made making take takes took taking bring brings brought bringing get gets got getting
        want wants wanted need needs needed like likes liked love loves loved hate hates hated
        leave leaves left leaving keep keeps kept keeping save saved stop stopped pay paid owe owes
        bother scare scared hit kiss kissed miss missed marry hold hug drive drove pick picked
        promise promised remind reminds reminded join joined follow followed meet text email
        excuse forgive trust believe kill killed killing
        """
    )

    /** Verbs after which both "him" and "how" (or "me" and a clause) are ordinary — left undecided. */
    private val CLAUSE_VERBS = words(
        "show shows showed showing tell tells told telling ask asks asked asking remind reminds reminded"
    )

    /** Nouns that name an intention — "the goal is to …", "my plan was to …". */
    private val AIM_NOUNS = words(
        """
        goal aim plan idea point purpose job task trick key way intention objective mission hope dream
        solution answer option approach step thing priority challenge duty role target strategy
        """
    )

    private val AIM_NOUNS_PLURAL = words(
        "goals aims plans ideas jobs tasks intentions objectives hopes dreams solutions options steps priorities"
    )

    /** Two-word keys: each of [first] followed by each word of [second] — "goal is", "goal was". */
    private fun pairs(first: Set<String>, second: String): Set<String> =
        first.flatMap { a -> words(second).map { b -> "$a $b" } }.toSet()

    private val POSSESSIVES = words("my your his her their our its")

    init {
        // ---- me / we ---------------------------------------------------------------------------------
        rule("me", over = "we", after = OBJECT_VERBS + PREPOSITIONS + words("than it's that's"))
        rule(
            "we",
            over = "me",
            after = words(
                """
                $START and so when if that but because then while until since though although unless once
                where why how what which whether maybe now today tomorrow here there think thought hope
                guess sure said says well okay ok yes yeah oh can could should shall will would do did
                don't didn't can't won't are were aren't weren't must might may
                """
            )
        )
        rule("us", over = "uh", after = OBJECT_VERBS + PREPOSITIONS + words("than"))

        // ---- to / no ---------------------------------------------------------------------------------
        rule(
            "to",
            over = "no",
            after = words(
                """
                want wants wanted need needs needed have has had having going able unable try trying tried
                used like liked love loved hate supposed got ought about back go went come came comes
                listen talk talking talked how what where when wish hope hoping ready glad happy nice hard
                easy time way according due next close up down over out it them him her me you us
                something nothing anything someone seem seems seemed plan planning decided forget forgot
                begin began start started continue meant mean allowed forward access welcome thanks
                chance right enough lot much more sorry afraid likely order
                """
            )
        )
        rule(
            "no",
            over = "to",
            after = words(
                """
                $START oh hell uh um ah say said says saying there's are was were by under with for no
                well okay ok yeah god please absolutely
                """
            )
        )
        // "is" alone goes with both ("there is no", "the goal is to"), so it is in neither list above; the
        // word before it decides (白い熊, 2026-12-22: "The goal is no"). A two-word rule is asked first, so
        // "the plans are to" also wins over the plain "are" above.
        rule("to", over = "no", after = pairs(AIM_NOUNS, "is was") + pairs(AIM_NOUNS_PLURAL, "are were"))
        rule("no", over = "to", after = pairs(words("there it this that here"), "is was"))

        // ---- of / if / or ----------------------------------------------------------------------------
        rule(
            "of",
            over = "if or",
            after = words(
                """
                one out all some kind kinds sort sorts lot lots because most many much part parts couple
                bunch number rest end top front side middle instead type types piece pieces bit each none
                any both half few plenty full think thinking thought afraid proud tired sick aware capable
                ahead outside inside copy list pair group member members name variety majority result
                cause example version state amount level cup glass bottle idea sense lack made heard
                """
            )
        )
        rule(
            "if",
            over = "of or",
            after = words(
                """
                $START and even as but what wonder wondering wondered know see ask asked asking only
                check sure doubt unsure okay ok fine especially except mind sorry not
                """
            )
        )
        rule(
            "or",
            over = "of if",
            after = words("more two three four five six ten sooner yes right good true today tonight tomorrow")
        )

        // ---- is / am / as / so -----------------------------------------------------------------------
        rule(
            "is",
            over = "oh",
            after = words(
                """
                it that he she there what who this here where how why which everything nothing something
                everyone name time problem thing point question life world man guy girl money mom dad all
                """
            )
        )
        rule("am", over = "em aw", after = words("i who what where how why so nor neither"))
        rule(
            "as",
            over = "ah eh",
            after = words(
                """
                such same well soon long much far good known just twice work working act serve used use
                see seen regarded not half many fast quickly bad big old little late early often hard easy
                simple important possible
                """
            )
        )
        rule(
            "so",
            over = "hi",
            after = words(
                """
                $START and or do did think thought hope guess told not is was am are were it's i'm be been
                ever even if why how just really feel feels seems looks sounds love like thank thanks miss
                doing done isn't wasn't don't never always get got getting it that this you me him her them
                us there here now okay well right yeah
                """
            )
        )
        rule("hi", over = "so", after = words("oh hey"))

        // ---- that / then / than ----------------------------------------------------------------------
        rule(
            "than",
            over = "that then",
            after = words(
                """
                more less better worse rather other bigger smaller larger higher lower faster slower older
                younger longer shorter easier harder greater fewer further farther sooner later earlier
                stronger weaker cheaper closer different smarter taller safer quicker nicer hotter colder
                darker lighter heavier richer poorer deeper wider louder happier
                """
            )
        )
        rule(
            "then",
            over = "that than",
            after = words("and but since until till by back okay ok well alright fine oh first right again")
        )
        rule(
            "that",
            over = "then than",
            after = words(
                """
                like know think so sure say said says hope believe means mean do did doing about with for
                of is was see hear heard all not love at in on to glad sorry told tell after before except
                understand remember forget want need get got if what isn't wasn't does doesn't
                """
            )
        )

        // ---- what / when, him / how ------------------------------------------------------------------
        rule(
            "when",
            over = "what",
            after = words(
                """
                since until till even especially only except remember happens happened there here home
                later again day days time times moment night year years
                """
            )
        )
        rule(
            "what",
            over = "when",
            after = words(
                """
                $START know see tell guess about of for do did does so that's is exactly wonder matter like
                understand hear heard to on with from at into or
                """
            )
        )
        rule(
            "him",
            over = "how",
            after = OBJECT_VERBS - CLAUSE_VERBS + (PREPOSITIONS - words("about on")) + words("than")
        )
        rule(
            "how",
            over = "him",
            after = words(
                """
                $START know knows knew learn learned understand explain wonder wondering matter that's is
                exactly about and so but or idea out see guess amazing funny crazy oh hey hi well okay
                anyway me you us them on
                """
            )
        )

        // ---- A verb after "to" and the auxiliaries, its same-tap rival elsewhere ------------------------
        rule(
            "get",
            over = "yet",
            after = BASE_VERB + I_YOU_WE_THEY + words(
                "just never always really go come please then ever still only even finally actually probably let lets"
            )
        )
        rule(
            "yet",
            over = "get",
            after = words(
                """
                not done there here ready finished over started arrived home anything it that this them him
                her back happened called eaten decided seen heard know sure awake dead married
                """
            )
        )
        rule(
            "say",
            over = "had hey sad",
            after = BASE_VERB + words("dare not even please let lets")
        )
        rule(
            "had",
            over = "say hey sad",
            after = words(
                """
                i we they he she it who have has having already only i'd we'd you'd he'd she'd they'd once
                which also still recently
                """
            )
        )
        rule("hey", over = "had say sad", after = words(START))
        rule(
            "sad",
            over = "had say hey",
            after = words(
                """
                so very too really feel feeling felt is was am are were i'm it's that's be how pretty quite
                look looks sounds seem seems bit little more being
                """
            )
        )
        rule(
            "want",
            over = "went",
            after = BASE_VERB + I_YOU_WE_THEY + words("really just still only even people ever not")
        )
        rule(
            "went",
            over = "want",
            after = words(
                """
                he she it then everything who that which time things once yesterday already nearly almost
                somehow eventually finally later mom dad
                """
            )
        )
        rule(
            "take",
            over = "name",
            after = BASE_VERB + I_YOU_WE_THEY + words("and just never always please then not let lets go come")
        )
        rule(
            "name",
            over = "take",
            after = POSSESSIVES + words(
                "the a first last full real user file same brand family middle domain pen code another whose new by"
            )
        )
        rule("make", over = "wake mama", after = BASE_VERB + I_YOU_WE_THEY)
        rule("tell", over = "ball bell", after = BASE_VERB + I_YOU_WE_THEY)
        rule("see", over = "sea", after = BASE_VERB + I_YOU_WE_THEY)
        rule("find", over = "ring", after = BASE_VERB + I_YOU_WE_THEY)
        rule("call", over = "cell", after = BASE_VERB + I_YOU_WE_THEY)
        rule("have", over = "save", after = I_YOU_WE_THEY + words("would could should might must don't didn't"))
        rule("ball", over = "tell", after = POSSESSIVES + words("the a this that"))
        rule("bell", over = "tell", after = words("door church school dinner alarm"))
        rule("sea", over = "see", after = words("the at by dead red black north deep open"))
        rule("ring", over = "find", after = POSSESSIVES + words("the a this that wedding engagement diamond gold"))
        rule("cell", over = "call", after = POSSESSIVES + words("the a prison jail stem blood each every single"))

        // ---- going / doing, gonna / gotta, does / goes, done / gone, did / god / dog ---------------------
        rule(
            "going",
            over = "doing",
            after = words(
                """
                keep keeps kept get got it it's is not was isn't wasn't aren't ain't i'm we're they're he's
                she's you're that's what's things everything where never still are am who's
                """
            )
        )
        rule(
            "doing",
            over = "going",
            after = words(
                """
                by of for stop stopped start started like enjoy worth been from about without try tried
                remember finish finished up you guys in after before than mind imagine consider avoid
                practice love hate fun trouble what while when
                """
            )
        )
        rule(
            "gonna",
            over = "gotta",
            after = words(
                """
                i'm you're we're they're he's she's it's that's what's who's are is am was were not ain't
                isn't aren't never there's things everything this that it who where when how what
                """
            )
        )
        rule(
            "gotta",
            over = "gonna",
            after = words("i you we they i've you've we've they've got have has somebody someone man guys people sometimes")
        )
        rule(
            "does",
            over = "goes",
            after = words(
                """
                $START what how why where when which nor neither than really sure certainly long much often
                if whether because since
                """
            )
        )
        rule(
            "goes",
            over = "does",
            after = words(
                "there here everything anything something nothing life story saying song list same road money rumor word"
            )
        )
        rule(
            "done",
            over = "gone",
            after = words(
                """
                get got gets getting well i'm we're you're almost nearly it this that things work job
                something anything nothing you not when once after until we am are we've they've damage
                being properly easily half
                """
            )
        )
        rule(
            "gone",
            over = "done",
            after = words("long far he's she's they're were weren't ain't has who's everyone's everybody's stay")
        )
        rule("god", over = "did dog", after = words("oh my thank thanks dear to in of almighty"))
        rule(
            "dog",
            over = "did god",
            after = words("the a your his her their our hot bad big little old sick lucky guide pet stray police")
        )
        rule(
            "did",
            over = "god dog",
            after = I_YOU_WE_THEY + words(
                "he she it what how why where when who never sure really just already ever only so as than and but that which if because"
            )
        )
        rule(
            "got",
            over = "don",
            after = I_YOU_WE_THEY + words(
                """
                he she it i've you've we've they've he's she's it's who's have has had haven't hasn't just
                never already finally really only also still ever not and but that who what which then
                almost nearly
                """
            )
        )

        // ---- not / bit, will / kill, been / beat, here / safe, well / wall, more / wife ------------------
        rule(
            "bit",
            over = "not",
            after = words("a little tiny wee every one last first best funny got get the same each next nice small wrong")
        )
        rule(
            "kill",
            over = "will",
            after = BASE_VERB - words("will") + words("or please")
        )
        rule(
            "beat",
            over = "been",
            after = BASE_VERB + words("the a heart dead drum we")
        )
        rule(
            "safe",
            over = "here",
            after = words(
                """
                be stay stays staying keep kept keeping feel feels felt feeling perfectly completely totally
                very quite a the play more less as drive travel travels arrived super extremely relatively
                reasonably fairly generally
                """
            )
        )
        rule(
            "wall",
            over = "well",
            after = POSSESSIVES + words(
                """
                the a brick stone back front north south east west fourth concrete glass side kitchen
                bedroom bathroom garden city castle each every white blank far opposite whole entire rear
                outer inner thick thin
                """
            )
        )
        rule(
            "wife",
            over = "more",
            after = words(
                "my your his ex new first second late former beautiful lovely dear future pregnant loving trophy whose"
            )
        )
        rule(
            "fight",
            over = "right",
            after = BASE_VERB + words(
                """
                a big good fair food fist bar street pillow sword gun knife dog cat title boss next real
                never still they we started start prize snowball bull water tough hard bloody losing this
                every another each final dirty
                """
            )
        )
        rule(
            "onto",
            over = "into",
            after = words(
                """
                hold holding held hang hanging hung hop hopped climb climbed climbing step stepped stepping
                latch latched grab cling clung load loaded projected mapped map lock locked hooked hook
                pasted sprayed glued taped screwed mounted bolted
                """
            )
        )

        // ---- some / home, love / live ----------------------------------------------------------------
        rule(
            "home",
            over = "some",
            after = POSSESSIVES + words(
                """
                at go going went goes come coming came comes back stay staying stayed drive driving drove
                walk walking walked head heading headed way ride i'm we're you're he's she's they're am
                arrive arrived return returned returning fly flying flew welcome from leave leaving left
                the a new nursing funeral sweet feel feels almost already safely safe straight nobody not
                isn't wasn't aren't weren't once phone call stuck sitting kids
                """
            )
        )
        rule(
            "some",
            over = "home",
            after = words(
                """
                have has had having need needs needed want wants wanted buy bought find found make made
                making give gave for with of in on do did doing done add added try tried eat drink grab
                there's were see saw seen know knew met spend spent use used using after or only me us put
                pick picked save saved show raise lose lost wear read watch play hear heard learn learned
                earn borrow lend order ordered cook cooked pour mix apply quite into through during
                """
            )
        )
        rule(
            "love",
            over = "live",
            after = POSSESSIVES + words(
                """
                i in true first much of really absolutely truly always would i'd we'd you'd he'd she'd
                they'd make making made for send sending sends puppy tough self free the with
                """
            )
        )
        rule(
            "live",
            over = "love",
            after = words("where can't cannot long go going went are we're now people who a only let come")
        )

        // ---- kind / mind / king / wind ---------------------------------------------------------------
        rule(
            "mind",
            over = "kind king wind",
            after = POSSESSIVES + words(
                "don't doesn't didn't never wouldn't in to of you open sick dirty brilliant criminal human one's own"
            )
        )
        rule(
            "kind",
            over = "mind king wind",
            after = words(
                """
                what which some any that this same each other another different right wrong certain special
                very so too really are be how always weird strange best worst one all no you're he's she's
                that's were being most extremely incredibly awfully
                """
            )
        )
        rule(
            "king",
            over = "kind mind wind",
            after = words(
                "burger lion luther stephen old young future rightful crowned became prom homecoming pirate mad evil drag"
            )
        )
        rule(
            "wind",
            over = "kind mind king",
            after = words(
                "strong cold north south east west solar gentle light warm hot icy second tail cross break breaking howling bitter fair stiff desert sea mountain fresh"
            )
        )

        // ---- man / men / met / wet / web -------------------------------------------------------------
        rule(
            "man",
            over = "men met wet web",
            after = words(
                """
                a old young my good bad big poor rich dead hey oh yeah yo thanks one this that every each
                another which best wise brave lucky family iron super mail snow fire police business sales
                new great nice funny strange crazy mad sick tall short fat handsome con mystery invisible
                wrong right main
                """
            )
        )
        rule(
            "men",
            over = "man met wet web",
            after = words(
                """
                two three four five six seven eight nine ten many few several some all these those most
                both more armed hundred thousand dozen million our their his for among
                """
            )
        )
        rule(
            "met",
            over = "man men wet web",
            after = I_YOU_WE_THEY + words(
                """
                he she just never first ever already haven't hasn't hadn't have has had i've we've you've
                they've who finally recently once also actually be were weren't officially properly
                """
            )
        )
        rule(
            "wet",
            over = "man men met web",
            after = words(
                """
                get got getting gets soaking dripping so too still it's very really bit slightly completely
                totally are feels feel looks look kinda when wringing sopping i'm
                """
            )
        )
        rule(
            "web",
            over = "man men met wet",
            after = words("spider wide dark deep semantic static responsive tangled spider's")
        )

        // ---- way / may / mad / key -------------------------------------------------------------------
        rule(
            "may",
            over = "way mad key",
            after = I_YOU_WE_THEY + words(
                """
                he she it there who in people things results others users changes until since last next
                early late mid during before through till whoever anyone someone everyone nobody somebody
                anybody nothing something everything
                """
            )
        )
        rule(
            "way",
            over = "may mad key",
            after = POSSESSIVES + words(
                """
                the this that which no one another same other long right wrong best only easy hard good
                better great new old different half under either neither whatever whichever big bad fun
                nice simple quick fast safe proper certain particular similar own third second
                """
            )
        )
        rule(
            "mad",
            over = "way may key",
            after = words(
                """
                so very really get got getting gets go going gone went are am i'm you're he's she's they're
                we're still be being not pretty raving stark hopping completely absolutely like boiling
                isn't aren't wasn't looks sounds seems quite barking plain as
                """
            )
        )
        rule(
            "key",
            over = "way may mad",
            after = words(
                """
                api private public secret primary foreign master house car room door hotel spare skeleton
                encryption ssh gpg pgp license product activation security access shift enter return
                escape space tab control ctrl alt option command function delete backspace arrow low piano
                minor major signing session shared symmetric cluster modifier special each any pressed
                hardware physical soft compass flick single mic voice cursor
                """
            )
        )

        // ---- day / dad / gay, woman / women, whole / while -------------------------------------------
        rule(
            "dad",
            over = "day gay",
            after = POSSESSIVES + words(
                """
                hey hi thanks sorry bye yes dear please with tell ask call like than about if when where's
                miss saw told asked called
                """
            )
        )
        rule(
            "day",
            over = "dad gay",
            after = words(
                """
                the a one every each all this that same next last first second third other another some
                per good nice great bad long big whole entire single rainy sunny of by pay christmas
                valentine's mother's father's year's rest work school wedding election judgment game match
                opening sports field snow sick lucky modern present mid half full
                """
            )
        )
        rule(
            "woman",
            over = "women",
            after = words(
                """
                a this that one another every each old young your his beautiful married pregnant wonderful
                lovely wise strong crazy single poor dead wrong right first only same which independent
                grown wonder cat business police super second
                """
            )
        )
        rule(
            "women",
            over = "woman",
            after = words(
                """
                two three four five six seven eight nine ten many few several some all these those most
                both more of for and with about between among against hundred thousand million dozen
                older younger were love hate chasing by hot naked working
                """
            )
        )
        rule(
            "while",
            over = "whole",
            after = words(
                """
                but even especially little long short me it him them us here there home up down off
                today ok well phone car worth wait happened die died sleep asleep work working driving
                eating mean
                """
            )
        )
        rule(
            "whole",
            over = "while",
            after = POSSESSIVES + words("the this that one made make feel swallowed eaten")
        )

        // ---- feel / real, big / boy ------------------------------------------------------------------
        rule(
            "feel",
            over = "real",
            after = BASE_VERB + I_YOU_WE_THEY + words(
                """
                just still always never sometimes often also me him them us people things let lets
                kinda sorta honestly actually personally genuinely please
                """
            )
        )
        rule(
            "real",
            over = "feel",
            // "her" goes both ways ("makes her feel", "her real name") and is in neither list.
            after = POSSESSIVES - words("her") + words(
                """
                the a for is was are were it's that's get getting got very so too in of some any no be
                being seems seem looks look sounds feels become became becomes isn't wasn't aren't one
                only first last another with from into about like than quite pretty super totally
                something anything nothing someone has have had need what's who's
                """
            )
        )
        rule(
            "boy",
            over = "big",
            after = words(
                """
                good bad little old young poor oh atta baby big small dear lover cow paper bus pool toy
                birthday golden lost naughty clever brave sweet lovely teenage game smart silly stupid
                lucky wonder errand stable whipping altar choir mama's mummy's daddy's home our
                """
            )
        )
        rule(
            "big",
            over = "boy",
            after = words(
                """
                a so too very really pretty how as is was are were it's that's no get getting go think
                dream win quite kinda super one some any another extra not isn't wasn't of with for in
                into make made makes have has had having got his her their
                """
            )
        )

        // ---- it / in / on ----------------------------------------------------------------------------
        rule(
            "it",
            over = "in on",
            after = words(
                """
                $START do did does doing done isn't wasn't get got getting gets making makes take took
                taking takes like liked likes love loved loves hate want wanted wants need needs needed
                see saw seen know knew think thought say said says saying keep kept leave left let lets
                give gave giving try tried fix fixed read hear heard feel felt have had has having about
                for with from of to at by into onto through over under without behind around near against
                inside than that if when because but what how why where whether until while before after
                so then guess hope sure maybe doesn't didn't won't can could would should will wouldn't
                couldn't hasn't call called calling enjoy enjoyed forget forgot remember understand mean
                meant hit kill stop stopped finish finished buy bought sell sold send sent show watch
                watched open close break broke lose miss missed write wrote eat drink cut push pull throw
                catch handle appreciate deserve doubt worth damn screw admit imagine consider explain test
                wear
                """
            )
        )
        rule(
            "in",
            over = "it on",
            after = words(
                """
                live lives lived living stay stayed staying came interested involved located born stuck
                trapped fall fell falling here somewhere anywhere everywhere people someone everyone
                everything something nothing anything one all still only even especially just also not
                been being are were am time place room happened happens shown included mentioned described
                listed stored saved specified defined implemented participate participated invest invested
                specialize result resulted succeed log logged sign plug fill filled zoom arrive arrived
                appear appeared remain remained exist exists day days week weeks month months years times
                first last best biggest largest anyone students children kids life things difference
                changes increase decrease role part interest faith hole pain hand earlier late once twice
                deep wrapped covered dressed drowning swimming buried hidden hiding standing walking
                driving running playing waiting studying travelling traveling landed
                """
            )
        )
        rule(
            "on",
            over = "it in",
            after = words(
                """
                come go going goes went hold hang carry carried move moving moved based depends depend
                depending focus focused focusing rely relies count counting bet work working worked turned
                later click clicked clicking tap tapped tapping stand stepped step switch switched comment
                comments commented insist insisted agree agreed decide decided plan planning concentrate
                hooked grew impact effect influence emphasis attack hands eye eyes spot right straight
                dead spent spend spending cheat cheated cheating crush lights light clothes shoes pants
                ride runs head congratulations congrats information info details update updates report
                article book thoughts opinion view views pick picking dwell posted released
                """
            )
        )

        // ---- at / an ---------------------------------------------------------------------------------
        rule(
            "an",
            over = "at",
            after = words(
                """
                is as for with in on by from of to into like have has had having got get need needs want
                wants made make makes making take took takes taking it's that's he's she's there's what
                such quite half just without after before within under about than or use uses used using
                create created creating add added adding write wrote send sent find found see saw seen
                hear heard become became becomes becoming provide provides include includes requires
                require contains returns return pass choose select enter install build buy bought eat ate
                me him us
                """
            )
        )
        rule(
            "at",
            over = "an",
            after = words(
                """
                look looks looked looking stare stared staring laugh laughed laughing smile smiled yell
                yelled yelling shout point pointed aim aimed arrive arrived arrives stay stayed staying
                good bad great better best terrible mad angry surprised amazed works meet met back up down
                right still available located held starts started ends begins opens tomorrow today tonight
                monday tuesday wednesday thursday friday saturday sunday morning evening later here there
                were are we're they're sitting standing throw threw thrown shot shoot shooting hint hinted
                glance glanced wave waved barking scream screamed screaming wink winked time party dinner
                lunch job student professor engineer worked work one stop stopped stops land landed
                """
            )
        )

        // ---- do / go (only where the word before really tells) -----------------------------------------
        rule(
            "do",
            over = "go",
            after = words(
                """
                $START what how why where when who which i really people so as than nor neither only also
                actually sure certainly
                """
            )
        )
        // ---- its / it's, were / we're ----------------------------------------------------------------
        // The contraction leads when nothing speaks ([ContextPeerRanker.rankContractions]).
        rule(
            "its",
            over = "it's",
            after = words(
                """
                of in on with from to by at into onto through under within despite has had have lost during
                around behind against throughout beyond inside outside upon
                """
            )
        )
        rule(
            "were",
            over = "we're",
            after = words(
                """
                you they we there these those i he she it who which people things others children kids parents
                friends men women results days
                """
            )
        )
        rule(
            "go",
            over = "do",
            after = words("let's lets gotta then now let letting him her them us it better the a go often")
        )
    }

    private val byLeader: Map<String, List<Rule>> =
        rules.flatMap { rule -> rule.over.map { it to rule } }.groupBy({ it.first }, { it.second })

    /** Every rule, for the consistency test. */
    fun allRules(): List<Rule> = rules

    /**
     * The peer that should lead in [context] instead of [leader], or null when no rule speaks. [peers] are
     * the lower-cased words the taps spell in full.
     */
    fun preferred(context: ContextPeerRanker.WordContext, leader: String, peers: Collection<String>): String? {
        val key = if (context.sentenceStart) START else context.previousWord ?: return null
        val candidates = byLeader[leader] ?: return null
        // The two words before speak first: they know more than the last one alone.
        val twoWords = context.wordBefore?.takeUnless { context.sentenceStart }?.let { "$it $key" }
        if (twoWords != null) {
            candidates.firstOrNull { twoWords in it.after && it.prefer in peers }?.let { return it.prefer }
        }
        return candidates.firstOrNull { key in it.after && it.prefer in peers }?.prefer
    }
}
